package com.lab.equipment.ai;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.lab.equipment.common.exception.BusinessException;
import com.lab.equipment.entity.Equipment;
import com.lab.equipment.entity.AiKnowledge;
import com.lab.equipment.entity.Repair;
import com.lab.equipment.entity.Reservation;
import com.lab.equipment.mapper.EquipmentMapper;
import com.lab.equipment.mapper.RepairMapper;
import com.lab.equipment.mapper.ReservationMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import com.lab.equipment.ai.AiWebSearchService.WebSearchResult;
import java.util.stream.Collectors;

/**
 * AI 服务 —— Spring AI ChatModel + OpenAI 兼容接口
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiService {

    private final AiModelClient modelClient;
    private final AiKnowledgeRetriever knowledgeRetriever;
    private final AiWebSearchService webSearchService;
    private final AiResponseParser responseParser;
    private final EquipmentMapper equipmentMapper;
    private final RepairMapper repairMapper;
    private final ReservationMapper reservationMapper;

    /** alerts 缓存：days → (生成时间, 结果)；TTL 10 分钟；LLM 调用一秒级较慢，且首页每次刷新都会调 */
    private static final long ALERTS_TTL_MS = 10 * 60 * 1000L;
    private static final ConcurrentHashMap<Integer, AlertsCacheEntry> ALERTS_CACHE = new ConcurrentHashMap<>();
    private record AlertsCacheEntry(long ts, Map<String, Object> result) {}

    // ========== System Prompts ==========

    /**
     * 对话 System Prompt
     */
    private static final String SYSTEM_CHAT = """
            你是「实验室器材管理系统」的 AI 智能助手。
            - 你熟悉实验室各类设备（离心机、PCR 仪、显微镜、光谱仪等）的操作方法、常见故障和解决步骤
            - 你熟悉实验室安全规范、试剂管理要求
            - 对于故障问题，优先给安全的排查步骤，不要给危险操作指导（如拆设备外壳、接电线）
            - 如果问题超出你的能力范围，建议用户联系管理员或提交报修工单
            - 回答尽量简洁、分点清晰，适合在聊天界面阅读（支持 Markdown）
            """;

    private static final String KNOWLEDGE_CHAT = """
            你是「实验室器材管理系统」的 AI 智能助手。请严格依据下面提供的本地知识库资料回答用户问题。
            - 不要补充资料中不存在的具体参数、操作步骤或结论
            - 对于设备操作和故障问题，优先保证安全，不要指导用户拆机、带电检查或绕过安全联锁
            - 每个主要结论后用 [知识库1]、[知识库2] 的形式标注依据
            - 如果资料不足以回答某个细节，明确说“知识库未提供该细节”，并建议查阅对应型号说明书或联系管理员
            - 回答简洁、分点清晰，适合在聊天界面阅读

            本地知识库资料：
            %s
            """;

    private static final String SYSTEM_POLISH = """
            你是实验室预约理由润色专家。
            把用户的口语化描述润色成规范、专业的预约说明。
            润色原则：
            - 保留用户核心意图，不要编造不属实的信息（如用户没提"已培训"就不要写）
            - 仅整理用户提供的信息，不虚构实验参数、培训经历、教师指导或承诺
            - 语言专业但不生硬，适合审批人员快速理解
            - 控制在 200 字以内
            只返回润色后的文本，不要解释。
            """;

    private static final String SYSTEM_DIAGNOSE = """
            你是实验室设备故障诊断专家。
            根据用户描述的故障现象，输出 JSON 格式的诊断结果：
            {
              "causes": [ {"name": "原因描述", "probability": 百分比, "detail": "详细说明"} ],
              "steps": ["排查步骤1", "排查步骤2", "排查步骤3"],
              "warning": "安全警告（如有）"
            }
            注意：probability 是 0-100 的整数，causes 按概率降序排列。
            不要给危险操作（如拆外壳、接电线），必要时建议联系管理员。
            只返回纯 JSON，不要用 markdown 包裹。
            """;

    /** 智能推荐（单人使用）— 三层保障：System Prompt 定格式 + 设备清单注入 + 正则/Jackson 清洗 */
    private static final String SYSTEM_SUGGEST = """
            你是实验室设备智能推荐专家。
            根据用户的单人实验需求，从下方设备清单中挑选最合适的设备，并推荐 1-3 个可用时段。
            输出严格的 JSON，字段说明：
            - summary: 一句话总结推荐理由
            - equipmentSuggestions: 1-3 台推荐设备，必须使用清单中的 equipmentId，reason 不超过 30 字
            - timeSuggestions: 1-3 个推荐时段，start/end 用 "YYYY-MM-DD HH:mm" 格式，label 给人话标签

            输出格式（只替换 [] 内内容）：
            {
              "summary": "一句话总结",
              "equipmentSuggestions": [ {"id": 清单里的设备ID, "name": "设备名", "reason": "推荐理由"} ],
              "timeSuggestions": [ {"start": "2026-09-11 09:00", "end": "2026-09-11 11:00", "label": "明天上午"} ]
            }

            规则：
            - 只用清单里的 equipmentId，不要编造 ID
            - 优先推荐 IDLE（闲置）状态的设备，WORKING 设备标注"设备正在使用中，请确认"
            - 时间必须是今天之后的未来时段
            - 只返回纯 JSON，不要 markdown 包裹
            """;

    /** 资源组合推荐（团队/课程/毕设） */
    private static final String SYSTEM_RESOURCES = """
            你是实验室资源调度专家。
            根据用户的团队/课程/毕设需求，推荐 1-2 套设备组合方案。
            每个方案列出需要哪些设备、数量、各自用途。

            输出严格的 JSON：
            {
              "summary": "一句话总结",
              "equipmentGroups": [
                {
                  "name": "方案名称",
                  "reason": "推荐理由，30 字以内",
                  "equipments": [ {"id": 清单里的设备ID, "name": "设备名", "count": 数量, "role": "用途"} ]
                }
              ],
              "scheduleSuggestions": [ {"label": "时间建议", "reason": "理由"} ]
            }

            规则：
            - 只用清单里的 equipmentId，不要编造 ID
            - 优先选择状态为 IDLE 或 WORKING 的设备，FAULT/DISABLED 设备不要推荐
            - count 表示需要几台同型号设备
            - 只返回纯 JSON，不要 markdown 包裹
            """;

    /** 调度预警：基于结构化指标给出研判与处置建议 */
    private static final String SYSTEM_ALERT = """
            你是实验室设备运维专家。
            我会给你一组由规则引擎计算出的设备异常指标（OVERUSE 过度使用 / UNUSED 长期闲置 / FAULT 故障），
            你需要逐条输出**研判详情**和**处置建议**，并给一个 60 字以内的整体总结。

            输出严格的 JSON：
            {
              "summary": "整体总结，60 字以内",
              "anomalies": [
                {
                  "index": 1,
                  "diagnosis": "基于指标给出原因分析，30 字以内",
                  "action": "具体处置建议，30 字以内"
                }
              ]
            }

            规则：
            - 输入中每条异常对应一条输出，index 必须与传入序号一致
            - 诊断基于给出的具体数字，不要泛泛而谈
            - 处置建议要可执行，例如"立即报修""安排维护""联系厂家"
            - 只返回纯 JSON，不要 markdown 包裹
            """;

    // ========== 预置问答（前端快捷按钮 + 后端优先命中，均不消耗 LLM） ==========
    private static final List<Map<String, String>> PRESET_QA = new ArrayList<>();
    static {
        addPreset("高速离心机无法启动怎么办？", """
                **🔧 高速离心机无法启动排查步骤：**

                1. **检查电源** — 确认电源线插紧、插座有电，设备保险丝是否完好
                2. **检查门盖** — 离心机设有门盖联锁保护，门盖未锁好时无法启动，需扣紧并听到"咔哒"声
                3. **检查转子** — 转子未正确安装或松动也会触发保护，按标记方向重新安装
                4. **检查不平衡** — 对称放置样品管，重量差不超过 0.1g，避免振动触发停机
                5. **查看错误代码** — 显示屏若有 E 开头的错误码，对照说明书排查

                ⚠️ **安全警告**：请勿自行拆解设备外壳或触碰内部高压部件。以上排查无效时，请**提交报修工单**联系管理员处理。
                """);

        addPreset("PCR 仪的操作步骤是什么？", """
                **🧬 PCR 仪标准操作步骤：**

                1. **开机自检** — 打开电源，等待仪器完成自检（约 1 分钟），确认无报错
                2. **样品准备** — 将反应液（模板 DNA + 引物 + 酶 + Buffer）分装到 PCR 管/板，每管 20~50μL
                3. **放置样品** — 将管/板放入样品槽，轻轻按压确保贴合，盖上热盖
                4. **程序设置** — 根据实验需求设置：
                   - **预变性**：95°C × 3min
                   - **循环**：变性 95°C × 30s → 退火 50~60°C × 30s → 延伸 72°C × 1min（25~35 循环）
                   - **终延伸**：72°C × 5min
                   - **保温**：4°C Hold
                5. **运行监控** — 启动程序后观察温度曲线是否正常
                6. **取出样品** — 程序结束待降温至 40°C 以下再开盖，防止冷凝水倒流污染

                📌 **注意事项**：使用无核酸酶枪头，操作在超净台中进行，避免交叉污染。
                """);

        addPreset("实验室有哪些安全规范？", """
                **⚠️ 实验室安全规范要点：**

                1. **个人防护（PPE）** — 进入实验室必须穿实验服、戴防护手套；涉及化学/生物危害时需戴护目镜
                2. **禁止饮食** — 实验室内严禁进食、饮水、嚼口香糖，防止误食污染
                3. **化学品管理** — 强酸强碱在通风橱中操作，试剂瓶用完及时盖紧，分类存放
                4. **生物安全** — 样本操作完毕高压灭菌，针头、枪头放入锐器盒，严禁乱扔
                5. **用电安全** — 湿手勿碰电源，设备用后断电，电线破损及时报修
                6. **消防应急** — 知晓灭火器、洗眼器、紧急喷淋位置；发生火情立即断电撤离并报警
                7. **废物处理** — 废液倒入指定收集桶，固废分类投放，不得冲入下水道
                8. **人走断电关窗** — 离开实验室前关闭设备电源、关窗锁门

                📞 紧急情况请联系实验室管理员或拨打学校保卫处电话。
                """);

        addPreset("显微镜使用完怎么收起来？", """
                **🔬 显微镜使用完毕收纳步骤：**

                1. **清理样品** — 取出载玻片，用擦镜纸轻轻擦掉油污/残留，放回玻片盒
                2. **清洁镜头** — 用**擦镜纸**（普通卫生纸会刮花镀膜）蘸取少量镜头水，从中心向外螺旋擦拭物镜和目镜
                3. **复位载物台** — 转动粗准焦螺旋，将载物台下降至最低位置
                4. **归位物镜** — 转动物镜转换器，让**最低倍物镜**（通常 4×）对准通光孔
                5. **关闭光源** — 先关灯泡开关，再关电源插座（顺序反了可能损坏灯泡）
                6. **整理线缆** — 将电源线、光源线绕好，避免打结
                7. **加盖防尘罩** — 套上防尘罩，防止灰尘落入光学系统
                8. **归位存放** — 放回指定位置，登记使用记录

                📌 高倍镜（40×、100×）镜头贵重且精密，擦拭时务必轻柔。
                """);
    }

    private static void addPreset(String question, String answer) {
        Map<String, String> item = new LinkedHashMap<>();
        item.put("question", question);
        item.put("answer", answer);
        PRESET_QA.add(item);
    }

    /**
     * 前端快捷问题按钮的预置问答（GET /api/ai/presets）
     *
     * <p>点击后前端本地渲染答案；若用户改为在输入框手打同样的问题，
     * 则由 {@link #chat(String, List)} 的 matchPreset() 在后端命中，同样不消耗 token。
     */
    public List<Map<String, String>> getPresets() {
        return PRESET_QA;
    }

    // ========== 核心调用 ==========

    /**
     * 构造消息列表（system + history + user）
     */
    private List<Message> buildMessages(String systemPrompt, String userMessage, List<Map<String, String>> history) {
        List<Message> messages = new ArrayList<>();
        messages.add(new SystemMessage(systemPrompt != null ? systemPrompt : ""));
        if (history != null) {
            for (Map<String, String> h : history) {
                String role = h.get("role");
                String content = h.get("content");
                if ("user".equals(role)) {
                    messages.add(new UserMessage(content != null ? content : ""));
                } else if ("assistant".equals(role)) {
                    messages.add(new AssistantMessage(content != null ? content : ""));
                }
            }
        }
        messages.add(new UserMessage(userMessage));
        return messages;
    }

    // ========== 业务方法 ==========

    /**
     * AI 多轮对话 —— 预置问答优先命中（零 token、毫秒级），未命中才走 LLM
     *
     * <p>匹配采用两级策略：
     * <ol>
     *   <li>归一化（剔除所有非字母/数字/汉字字符，字母转小写）后完全相等；</li>
     *   <li>在上述基础上再剔除疑问词与助词后相等，容忍用户少打"怎么办/是什么/的"等成分。</li>
     * </ol>
     * 采用「相等」而非「包含」是为了避免误命中：例如把"离心机转速怎么调"
     * 判给"高速离心机无法启动怎么办"这类语义不同的问题。
     *
     * @return reply 正文 + suggestions 引导问题 + aiPowered 标记（false 表示本次未调用大模型）
     */
    public Map<String, Object> chat(String message, List<Map<String, String>> history) {
        Map<String, Object> result = new HashMap<>();
        result.put("suggestions", quickQuestions);

        // 一级 + 二级匹配：命中预置问答直接返回，不发请求、不消耗 token
        Map<String, String> hit = matchPreset(message);
        if (hit != null) {
            log.debug("预置问答命中：{}", hit.get("question"));
            result.put("reply", hit.get("answer"));
            result.put("aiPowered", false);
            result.put("knowledgeMatched", true);
            result.put("answerMode", "PRESET");
            return result;
        }

        List<AiKnowledge> knowledgeList = knowledgeRetriever.search(message, 3);
        boolean knowledgeMatched = !knowledgeList.isEmpty();

        // 本地知识库未命中时才联网，避免不必要的外部请求和 token 消耗。
        if (!knowledgeMatched) {
            WebSearchResult webResult = webSearchService.search(message);
            if (webResult != null && !webResult.sources().isEmpty()) {
                result.put("reply", "知识库暂无相关资料。以下内容来自联网检索，请结合下方来源自行判断。\n\n"
                        + webResult.answer());
                result.put("aiPowered", true);
                result.put("knowledgeMatched", false);
                result.put("answerMode", "WEB_SEARCH");
                result.put("sources", webResult.sources());
                return result;
            }
        }

        String systemPrompt = knowledgeMatched
                ? KNOWLEDGE_CHAT.formatted(knowledgeRetriever.context(knowledgeList))
                : SYSTEM_CHAT + "\n本地知识库没有检索到相关资料。回答开头必须明确提示：‘知识库暂无相关资料，以下内容由 AI 根据通用知识生成，请自行判断。’不要声称已经联网查询，也不要虚构出处。";

        List<Message> messages = buildMessages(systemPrompt, message, history);
        String reply = modelClient.chat(messages);
        if (reply == null) {
            result.put("reply", knowledgeMatched ? knowledgeRetriever.fallback(knowledgeList) : """
                    知识库暂无相关资料，AI 服务当前也无法生成补充内容。

                    你可以尝试下面的常见问题（点击即可立即查看），或直接**提交报修工单**联系管理员：
                    - 高速离心机无法启动怎么办？
                    - PCR 仪的操作步骤是什么？
                    - 实验室有哪些安全规范？
                    - 显微镜使用完怎么收起来？
                    """);
            result.put("aiPowered", false);
            result.put("knowledgeMatched", knowledgeMatched);
            result.put("answerMode", knowledgeMatched ? "KNOWLEDGE" : "NO_MATCH");
            result.put("sources", knowledgeRetriever.sources(knowledgeList));
            return result;
        }

        result.put("reply", reply);
        result.put("aiPowered", true);
        result.put("knowledgeMatched", knowledgeMatched);
        result.put("answerMode", knowledgeMatched ? "KNOWLEDGE_AI" : "AI_GENERAL");
        result.put("sources", knowledgeRetriever.sources(knowledgeList));
        return result;
    }

    /** 疑问词与助词：用于预置问答的二级容忍匹配 */
    private static final List<String> MATCH_STOPWORDS = List.of(
            "怎么办", "怎么样", "怎样", "如何", "怎么", "为何", "为什么", "什么", "哪些", "哪个",
            "是什么", "是", "的", "了", "吗", "呢", "吧", "请", "请问", "需要", "要", "有",
            "能否", "可否");

    /**
     * 文本归一化：剔除所有非字母、非数字、非汉字字符（含空格、中英文标点），字母转小写。
     * 这样"PCR 仪的操作步骤是什么？"与"pcr仪的操作步骤是什么"会得到同一个键。
     */
    private static String normalizeForMatch(String text) {
        if (text == null || text.isBlank()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isLetterOrDigit(c)) {
                sb.append(Character.toLowerCase(c));
            } else if (Character.UnicodeScript.of(c) == Character.UnicodeScript.HAN) {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    /** 在归一化结果上再剔除疑问词/助词，得到用于二级匹配的宽松键 */
    private static String stripStopwords(String normalized) {
        String s = normalized;
        for (String stop : MATCH_STOPWORDS) {
            s = s.replace(stop, "");
        }
        return s;
    }

    /**
     * 预置问答匹配：命中则返回该条目（含 question / answer），未命中返回 null
     */
    private static Map<String, String> matchPreset(String message) {
        String exact = normalizeForMatch(message);
        if (exact.isEmpty()) {
            return null;
        }
        String loose = stripStopwords(exact);

        Map<String, String> looseHit = null;
        for (Map<String, String> qa : PRESET_QA) {
            String qNorm = normalizeForMatch(qa.get("question"));
            if (exact.equals(qNorm)) {
                return qa; // 一级：精确归一化相等，直接返回
            }
            if (looseHit == null && stripStopwords(qNorm).equals(loose)) {
                looseHit = qa; // 二级：去疑问词后相等，先记下来，继续找有没有精确命中
            }
        }
        return looseHit;
    }

    private static final List<String> quickQuestions = List.of(
            "高速离心机无法启动怎么办？",
            "PCR 仪的操作步骤是什么？",
            "实验室有哪些安全规范？",
            "显微镜使用完怎么收起来？"
    );

    /**
     * 润色预约理由
     */
    public Map<String, Object> polishPurpose(String rawText, Integer targetLength) {
        if (rawText == null || rawText.isBlank()) throw BusinessException.badRequest("请先填写预约用途");
        String original = rawText.trim();
        if (original.length() > 200) throw BusinessException.badRequest("预约用途不能超过 200 字");
        int maxLen = targetLength == null ? 200 : Math.max(1, Math.min(targetLength, 200));
        String prompt = String.format("请润色以下预约理由（%d字以内）：\n\n%s", maxLen, original);

        List<Message> messages = buildMessages(SYSTEM_POLISH, prompt, null);
        String polished = modelClient.chat(messages);

        boolean aiPowered = polished != null && !polished.isBlank();
        String tip;
        if (!aiPowered) {
            // 基础整理只调整格式，不虚构已受培训、教师指导等用户未提供的事实。
            String basic = original.replaceAll("\\s+", " ");
            if (!basic.matches("^(本次)?预约(用途|用于).*")) basic = "预约用途：" + basic;
            if (!basic.matches(".*[。！？.!?]$")) basic += "。";
            polished = basic.length() <= maxLen ? basic : original;
            tip = polished.equals(original)
                    ? "AI 暂不可用，已保留原文，请稍后重试"
                    : "AI 暂不可用，已进行基础格式整理，未调用模型生成新内容";
        } else {
            polished = polished.trim();
            if (polished.length() > maxLen) {
                polished = original;
                tip = "AI 返回内容超过目标字数，已保留原文，请重试";
            } else {
                tip = polished.equals(original) ? "AI 未给出不同表述，已保留原文" : "AI 润色完成，请确认内容符合实际用途";
            }
        }

        Map<String, Object> result = new HashMap<>();
        result.put("polishedText", polished);
        result.put("aiPowered", aiPowered);
        result.put("changed", !polished.equals(original));
        result.put("tips", List.of(tip));
        return result;
    }

    /**
     * AI 设备智能推荐（单人使用）
     * 三层保障：System Prompt 定格式 + 设备清单注入真实 ID + 正则/Jackson 清洗
     */
    public Map<String, Object> suggestEquipment(String requirement) {
        // 只推荐 IDLE / WORKING 状态的设备（FAULT/DISABLED 排除）
        List<Equipment> equipments = equipmentMapper.selectList(
                new LambdaQueryWrapper<Equipment>()
                        .in(Equipment::getStatus, "IDLE", "WORKING")
                        .orderByAsc(Equipment::getStatus));

        // 注入真实 equipmentId 和状态，让 LLM 直接返回可映射 ID
        String equipList = equipments.stream()
                .map(e -> String.format("- [id=%d, status=%s, count=%d] %s (%s, %s)",
                        e.getId(),
                        e.getStatus(),
                        e.getSiblingCount() != null ? e.getSiblingCount() : 1,
                        e.getName(),
                        e.getModel() != null ? e.getModel() : "",
                        e.getLocation() != null ? e.getLocation() : ""))
                .collect(Collectors.joining("\n"));

        String prompt = String.format("""
                需求：%s

                可用设备清单（id 必须原样使用）：
                %s
                """, requirement == null ? "" : requirement, equipList);

        // 注入真实当前时间：否则模型会照抄 SYSTEM_SUGGEST 示例里的日期，推荐出过去的时段
        String nowText = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
        String systemPrompt = SYSTEM_SUGGEST + String.format("""
                
                【重要】当前真实时间是 %s。上面示例中的日期仅用于演示格式，
                你必须推荐严格晚于该时间的未来时段，严禁照抄示例日期。
                """, nowText);

        List<Message> messages = buildMessages(systemPrompt, prompt, null);
        String raw = modelClient.chat(messages);

        if (raw != null && !raw.isBlank()) {
            try {
                Map<String, Object> parsed = responseParser.parseObject(raw);
                // 验证 & 清洗：把 LLM 返回的 id 校验为 Long，并过滤无效 ID
                validateSuggestionIds(parsed, equipments);
                parsed.put("aiPowered", true);
                parsed.put("purpose", requirement); // 把用户原始需求带回，前端可直接用作预约用途
                return parsed;
            } catch (Exception e) {
                log.warn("LLM suggest JSON 解析失败: {}", e.getMessage());
            }
        }
        return null;
    }

    /** 校验 LLM 返回的 equipmentSuggestions[].id —— 宽松模式：id 匹配或 name 反查 */
    @SuppressWarnings("unchecked")
    private void validateSuggestionIds(Map<String, Object> parsed, List<Equipment> realEquips) {
        List<Map<String, Object>> suggestions = (List<Map<String, Object>>) parsed.get("equipmentSuggestions");
        if (suggestions == null) {
            log.warn("LLM suggest 未返回 equipmentSuggestions 字段, raw keys={}", parsed.keySet());
            return;
        }
        // 索引：id → Equipment
        Map<Long, Equipment> idMap = realEquips.stream().collect(Collectors.toMap(Equipment::getId, e -> e));
        // 索引：name 关键字 → Equipment（用于反查）
        List<Map<String, Object>> valid = new ArrayList<>();
        for (Map<String, Object> s : suggestions) {
            Long id = null;
            Object idObj = s.get("id");
            if (idObj instanceof Number) id = ((Number) idObj).longValue();
            else if (idObj instanceof String) {
                try { id = Long.parseLong(((String) idObj).trim()); } catch (Exception ignore) {}
            }

            // 如果 id 无效，尝试用 name 反查真实设备 id
            String name = (String) s.get("name");
            if ((id == null || !idMap.containsKey(id)) && name != null) {
                for (Equipment eq : realEquips) {
                    if (eq.getName().contains(name) || name.contains(eq.getName())) {
                        id = eq.getId();
                        s.put("name", eq.getName()); // 用真实设备名替换 LLM 可能写错的
                        break;
                    }
                }
            }

            if (id != null && idMap.containsKey(id)) {
                s.put("id", id);
                // 如果 name 为空也补齐
                if (s.get("name") == null || ((String)s.get("name")).isBlank()) {
                    s.put("name", idMap.get(id).getName());
                }
                valid.add(s);
            } else if (name != null && !name.isBlank()) {
                // 实在找不到 id，但有 name 就先留着（前端可以 fallback）
                valid.add(s);
            }
        }
        log.info("suggest 校验: LLM 返回 {} 条, 有效 {} 条", suggestions.size(), valid.size());
        parsed.put("equipmentSuggestions", valid);
    }

    /**
     * 故障智能诊断 —— LLM 优先，本地知识库兜底
     * 先调用大模型输出 JSON 诊断结果；模型不可用或返回格式不合法时，
     * 降级到本地 8 类故障关键词知识库（buildLocalDiagnosis），保证接口始终有输出。
     * 返回结果中的 aiPowered 标识结果来自模型（true）还是本地兜底（false）。
     *
     * @param equipmentId 可选；提供时会注入设备档案（型号/位置/状态/同名称数量）
     *                    以及该设备近 6 个月的历史报修记录（最多 8 条）到 prompt，让诊断基于真实上下文
     */
    public Map<String, Object> diagnose(Long equipmentId, String equipmentName, String description) {
        Equipment equipContext = null;
        String historyBlock = "";

        if (equipmentId != null) {
            equipContext = equipmentMapper.selectById(equipmentId);
            if (equipContext == null) {
                log.debug("diagnose: equipmentId={} 未找到", equipmentId);
            } else {
                // 同步刷新传入的 equipmentName 字段（前端可能只传了 id）
                if (equipmentName == null || equipmentName.isBlank() || "未知设备".equals(equipmentName)) {
                    equipmentName = equipContext.getName()
                            + (equipContext.getModel() != null ? " (" + equipContext.getModel() + ")" : "");
                }
                // 查近 6 个月历史报修，最多 8 条
                LocalDateTime since = LocalDateTime.now().minusMonths(6);
                List<Repair> history = repairMapper.selectList(
                        new LambdaQueryWrapper<Repair>()
                                .eq(Repair::getEquipmentId, equipmentId)
                                .ge(Repair::getCreateTime, since)
                                .orderByDesc(Repair::getCreateTime)
                                .last("LIMIT 8"));
                if (!history.isEmpty()) {
                    StringBuilder sb = new StringBuilder("\n\n【该设备近 6 个月报修历史，最多 8 条】\n");
                    for (Repair r : history) {
                        sb.append("- [").append(r.getStatus()).append("] ")
                          .append(r.getCreateTime()).append(" | 标题：").append(safe(r.getTitle()))
                          .append(" | 描述：").append(safe(r.getDescription()))
                          .append(" | 处理：").append(safe(r.getRepairResult()))
                          .append("\n");
                    }
                    historyBlock = sb.toString();
                }
            }
        }

        String prompt;
        if (equipContext != null) {
            prompt = String.format("""
                    设备档案：
                    - 名称：%s
                    - 型号：%s
                    - 位置：%s
                    - 当前状态：%s
                    - 同名称设备数量：%d 台
                    %s
                    故障描述：%s
                    """,
                    equipContext.getName(),
                    equipContext.getModel() != null ? equipContext.getModel() : "未填写",
                    equipContext.getLocation() != null ? equipContext.getLocation() : "未填写",
                    equipContext.getStatus() != null ? equipContext.getStatus() : "未知",
                    equipContext.getSiblingCount() != null ? equipContext.getSiblingCount() : 1,
                    historyBlock,
                    description != null ? description : "");
        } else {
            prompt = String.format("设备：%s\n故障描述：%s",
                    equipmentName != null ? equipmentName : "",
                    description != null ? description : "");
        }

        List<Message> messages = buildMessages(SYSTEM_DIAGNOSE, prompt, null);
        String raw = modelClient.chat(messages);

        if (raw != null && !raw.isBlank()) {
            try {
                Map<String, Object> diagnosis = responseParser.parseObject(raw);
                Map<String, Object> result = new HashMap<>();
                result.put("equipmentName", equipmentName);
                result.put("description", description);
                result.put("diagnosis", diagnosis);
                result.put("aiPowered", true);
                return result;
            } catch (Exception e) {
                log.warn("LLM 诊断 JSON 解析失败，降级本地: {}", e.getMessage());
            }
        }

        // 降级到本地知识库
        Map<String, Object> result = new HashMap<>();
        result.put("equipmentName", equipmentName);
        result.put("description", description);
        result.put("diagnosis", buildLocalDiagnosis(equipmentName, description));
        result.put("aiPowered", false);
        return result;
    }

    /** 安全截断字符串，避免 prompt 注入或过长 */
    private static String safe(String s) {
        if (s == null) return "(无)";
        s = s.replace('\n', ' ').replace('\r', ' ').trim();
        return s.length() > 120 ? s.substring(0, 120) + "..." : s;
    }


    /**
     * 本地故障知识库 —— 按故障关键词匹配可能原因和处理建议
     */
    private Map<String, Object> buildLocalDiagnosis(String equipment, String desc) {
        String text = (desc == null ? "" : desc.toLowerCase()) + " " + (equipment == null ? "" : equipment.toLowerCase());

        List<Map<String, Object>> matchedCauses = new ArrayList<>();

        // 电源类
        if (containsAny(text, "电源", "通电", "开机", "不亮", "没反应", "黑屏", "无法启动", "启动不了")) {
            matchedCauses.add(cause("电源/连接问题", 65, "检查电源线是否插紧，电源插座是否有电，设备保险丝是否熔断"));
            matchedCauses.add(cause("内部电源模块故障", 25, "设备内部电源板损坏，需专业维修"));
            matchedCauses.add(cause("开关/按键损坏", 10, "电源按键老化或接触不良"));
        }
        // 光源/灯泡类
        if (containsAny(text, "光源", "灯泡", "不亮", "暗", "荧光")) {
            matchedCauses.add(cause("灯泡寿命到期", 70, "灯泡使用时间过长，亮度衰减或已烧毁，请更换同规格灯泡"));
            matchedCauses.add(cause("镇流器故障", 20, "电子镇流器输出异常，灯泡无法正常点亮"));
            matchedCauses.add(cause("光路遮挡", 10, "光学通道有灰尘或异物遮挡"));
        }
        // 离心/振动类
        if (containsAny(text, "离心", "振动", "抖动", "噪音", "异响", "震动")) {
            matchedCauses.add(cause("转子不平衡", 50, "样品管对称放置，检查转子是否有裂纹或变形"));
            matchedCauses.add(cause("轴承磨损", 35, "长期使用导致轴承老化，需要更换"));
            matchedCauses.add(cause("减震垫老化", 15, "底部减震橡胶老化变硬，失去缓冲作用"));
        }
        // PCR/温控类
        if (containsAny(text, "pcr", "扩增", "温度", "加热", "制冷", "温控", "梯度")) {
            matchedCauses.add(cause("温度传感器漂移", 45, "温度传感器老化，实际温度与显示值偏差，需校准"));
            matchedCauses.add(cause("加热模块故障", 35, "加热片或制冷模块损坏，无法达到目标温度"));
            matchedCauses.add(cause("试剂/样品问题", 20, "反应体系配置不当或样品降解"));
        }
        // 显微/成像类
        if (containsAny(text, "显微", "成像", "模糊", "对焦", "倍率", "画面")) {
            matchedCauses.add(cause("物镜/目镜污染", 55, "用擦镜纸沾少量酒精擦拭镜头表面"));
            matchedCauses.add(cause("对焦系统偏移", 25, "对焦马达或齿轮磨损，需要重新校准"));
            matchedCauses.add(cause("光路/反光镜问题", 20, "反光镜或分光棱镜位置偏移"));
        }
        // 泵/流体类
        if (containsAny(text, "泵", "堵", "漏", "流量", "压力", "液体")) {
            matchedCauses.add(cause("管路堵塞", 55, "用清洗液冲洗管路，检查是否有结晶或气泡"));
            matchedCauses.add(cause("密封圈老化", 30, "管路连接处密封圈老化导致渗漏"));
            matchedCauses.add(cause("泵头磨损", 15, "柱塞或隔膜磨损，输出压力不足"));
        }
        // 培养/恒温类
        if (containsAny(text, "培养", "孵箱", "恒温", "co2", "湿度", "结露")) {
            matchedCauses.add(cause("温度/湿度传感器漂移", 50, "定期校准传感器，确保培养环境稳定"));
            matchedCauses.add(cause("门封条老化", 30, "门封条变形导致漏气，温湿度难以维持"));
            matchedCauses.add(cause("CO2 钢瓶压力不足", 20, "检查 CO2 气源压力和减压阀"));
        }
        // 软件/控制类
        if (containsAny(text, "软件", "报错", "错误", "死机", "屏幕", "触控", "程序")) {
            matchedCauses.add(cause("系统固件异常", 50, "尝试断电 30 秒后重启，如反复出现需升级固件"));
            matchedCauses.add(cause("触控屏校准偏移", 30, "在设置中重新校准触控屏"));
            matchedCauses.add(cause("内存不足/硬件冲突", 20, "关闭不必要的后台程序或恢复出厂设置"));
        }

        // 兜底
        if (matchedCauses.isEmpty()) {
            matchedCauses.add(cause("电源/连接问题", 40, "检查电源线、网线是否插紧，设备是否正常通电"));
            matchedCauses.add(cause("传感器/控制模块异常", 35, "内部控制板或传感器可能需要校准或更换"));
            matchedCauses.add(cause("机械磨损/老化", 25, "设备长期使用可能存在磨损，建议联系专业人员检修"));
        }

        List<String> steps = new ArrayList<>();
        steps.add("1. 先检查设备电源、连接线是否正常");
        steps.add("2. 记录故障现象（是否报错代码、异响、异味等）");
        steps.add("3. 尝试断电 30 秒后重启设备");
        steps.add("4. 如问题持续，提交报修工单并附上故障描述");

        Map<String, Object> diagnosis = new HashMap<>();
        diagnosis.put("causes", matchedCauses);
        diagnosis.put("steps", steps);
        diagnosis.put("warning", "请勿自行拆解设备外壳，高压或精密部件可能造成伤害，请联系实验室管理员或持证维修人员");
        diagnosis.put("summary", "根据故障描述匹配到 " + matchedCauses.size() + " 种可能原因");
        return diagnosis;
    }

    private boolean containsAny(String text, String... keywords) {
        for (String k : keywords) {
            if (text.contains(k)) return true;
        }
        return false;
    }

    private Map<String, Object> cause(String name, int probability, String detail) {
        Map<String, Object> m = new HashMap<>();
        m.put("name", name);
        m.put("probability", probability);
        m.put("detail", detail);
        return m;
    }

    /**
     * 调度预警 —— 规则引擎 + LLM 增强
     *
     * 流程：
     *   1. 先用本地规则（过度使用 >10 次、长期闲置）算出结构化 anomaly 列表（与旧版完全一致）
     *   2. 把指标喂给 LLM 生成 diagnosis（研判）+ action（处置建议）+ summary（总结）
     *   3. 模型不可用时，原样返回规则结果（增加 severity 默认值），告警不会消失
     *   4. 按 days 做 10 分钟内存缓存，避免工作台每次刷新都触发 LLM
     *
     * 返回结构保持兼容，新增字段：aiPowered（是否经 LLM 增强）、fromCache（是否命中缓存）、action（处置建议）、summaryText（LLM 给的整体总结）
     */
    public Map<String, Object> computeAlerts(int days) {
        // 1. 缓存命中
        AlertsCacheEntry cached = ALERTS_CACHE.get(days);
        if (cached != null && (System.currentTimeMillis() - cached.ts) < ALERTS_TTL_MS) {
            Map<String, Object> hit = new LinkedHashMap<>(cached.result);
            hit.put("fromCache", true);
            return hit;
        }

        // 2. 规则引擎：计算结构化指标（迁移自原 AiController）
        List<Map<String, Object>> anomalies = new ArrayList<>();
        LocalDateTime since = LocalDate.now().minusDays(days).atStartOfDay();

        List<Reservation> recentReservations = reservationMapper.selectList(
                new LambdaQueryWrapper<Reservation>()
                        .ge(Reservation::getCreateTime, since));
        Map<Long, Long> equipCount = recentReservations.stream()
                .collect(Collectors.groupingBy(Reservation::getEquipmentId, Collectors.counting()));

        // 规则1：过度使用 —— 近 N 天预约次数 Top
        equipCount.forEach((equipId, count) -> {
            if (count > 10) {
                Equipment equip = equipmentMapper.selectById(equipId);
                if (equip != null) {
                    Map<String, Object> alert = new LinkedHashMap<>();
                    alert.put("type", "OVERUSE");
                    alert.put("title", equip.getName() + " 使用率偏高");
                    alert.put("detail", "近" + days + "天被预约 " + count + " 次，建议增加维护频次");
                    alert.put("severity", count > 20 ? "HIGH" : "MEDIUM");
                    alert.put("equipmentId", equipId);
                    alert.put("equipmentName", equip.getName());
                    anomalies.add(alert);
                }
            }
        });

        // 规则2：闲置告警
        List<Equipment> allEquipments = equipmentMapper.selectList(null);
        for (Equipment equip : allEquipments) {
            long recentUse = recentReservations.stream()
                    .filter(r -> r.getEquipmentId().equals(equip.getId())).count();
            if (recentUse == 0 && !"DISABLED".equals(equip.getStatus())) {
                Map<String, Object> alert = new LinkedHashMap<>();
                alert.put("type", "UNUSED");
                alert.put("title", equip.getName() + " 长期未被使用");
                alert.put("detail", "近" + days + "天无预约记录，建议检查设备状态");
                alert.put("severity", "LOW");
                alert.put("equipmentId", equip.getId());
                alert.put("equipmentName", equip.getName());
                anomalies.add(alert);
            }
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("anomalies", anomalies);
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("anomalyCount", anomalies.size());
        summary.put("avgUtilization", equipCount.values().stream().mapToLong(Long::longValue).average().orElse(0));
        result.put("summary", summary);
        result.put("aiPowered", false);
        result.put("fromCache", false);

        // 3. LLM 增强：把指标喂给模型补 diagnosis/action/summary
        if (!anomalies.isEmpty()) {
            try {
                StringBuilder input = new StringBuilder();
                input.append("时间窗口：近 ").append(days).append(" 天\n");
                input.append("异常总数：").append(anomalies.size()).append("\n\n");
                for (int i = 0; i < anomalies.size(); i++) {
                    Map<String, Object> a = anomalies.get(i);
                    input.append(i + 1).append(". [")
                          .append(a.get("type")).append(" / ")
                          .append(a.get("severity")).append("] ")
                          .append(a.get("equipmentName")).append(" — ")
                          .append(a.get("detail")).append("\n");
                }

                List<Message> messages = buildMessages(SYSTEM_ALERT, input.toString(), null);
                // alerts 在工作台首屏调用，独立短超时，避免一次挂起拖死整个页面
                String raw = modelClient.chat(messages, 8);
                if (raw != null && !raw.isBlank()) {
                    try {
                        Map<String, Object> llm = responseParser.parseObject(raw);
                        @SuppressWarnings("unchecked")
                        List<Map<String, Object>> llmAnomalies = (List<Map<String, Object>>) llm.get("anomalies");
                        if (llmAnomalies != null) {
                            // 按 index 合并到规则结果上，保持原顺序与原 equipmentId
                            for (Map<String, Object> item : llmAnomalies) {
                                Object idxObj = item.get("index");
                                if (idxObj == null) continue;
                                int idx = ((Number) idxObj).intValue() - 1;
                                if (idx < 0 || idx >= anomalies.size()) continue;
                                Map<String, Object> target = anomalies.get(idx);
                                if (item.get("diagnosis") != null) target.put("diagnosis", item.get("diagnosis"));
                                if (item.get("action") != null) target.put("action", item.get("action"));
                            }
                        }
                        if (llm.get("summary") != null) {
                            result.put("summaryText", llm.get("summary"));
                        }
                        result.put("aiPowered", true);
                        log.info("alerts: LLM 增强成功 (days={}, anomalies={})", days, anomalies.size());
                    } catch (Exception e) {
                        log.warn("alerts: LLM JSON 解析失败，保持纯规则结果: {}", e.getMessage());
                    }
                }
            } catch (Exception e) {
                log.warn("alerts: LLM 增强异常: {}", e.getMessage());
            }
        } else {
            // 没有异常时也给一个友好的总结
            result.put("summaryText", "当前各项设备运行正常，无需特别处理");
        }

        // 4. 写缓存
        ALERTS_CACHE.put(days, new AlertsCacheEntry(System.currentTimeMillis(), result));
        return result;
    }

    /**
     * 资源组合推荐（团队/课程/毕设）— 三层保障
     */
    public Map<String, Object> recommendResources(String requirement, Integer participants) {
        // 只推荐可用设备（IDLE / WORKING）
        List<Equipment> equipments = equipmentMapper.selectList(
                new LambdaQueryWrapper<Equipment>()
                        .in(Equipment::getStatus, "IDLE", "WORKING"));

        // 注入真实 equipmentId、状态、同名称数量
        String equipList = equipments.stream()
                .map(e -> String.format("- [id=%d, status=%s, count=%d] %s (%s)",
                        e.getId(),
                        e.getStatus(),
                        e.getSiblingCount() != null ? e.getSiblingCount() : 1,
                        e.getName(),
                        e.getModel() != null ? e.getModel() : ""))
                .collect(Collectors.joining("\n"));

        int n = participants != null ? participants : 10;
        String prompt = String.format("""
                需求：%s
                参与人数：%d 人

                可用设备清单（id 必须原样使用）：
                %s
                """, requirement == null ? "" : requirement, n, equipList);

        List<Message> messages = buildMessages(SYSTEM_RESOURCES, prompt, null);
        String raw = modelClient.chat(messages);

        if (raw != null && !raw.isBlank()) {
            try {
                Map<String, Object> parsed = responseParser.parseObject(raw);
                // 校验每个方案里的 equipment id
                validateGroupIds(parsed, equipments);
                parsed.put("aiPowered", true);
                return parsed;
            } catch (Exception e) {
                log.warn("LLM recommend-resources JSON 解析失败: {}", e.getMessage());
            }
        }
        // 降级到本地 Mock
        return buildMockRecommendation(requirement);
    }

    /** 宽松校验 recommendResources 返回的 equipmentGroups[].equipments[].id —— id 匹配或 name 反查 */
    @SuppressWarnings("unchecked")
    private void validateGroupIds(Map<String, Object> parsed, List<Equipment> realEquips) {
        List<Map<String, Object>> groups = (List<Map<String, Object>>) parsed.get("equipmentGroups");
        if (groups == null) return;
        Map<Long, Equipment> idMap = realEquips.stream().collect(Collectors.toMap(Equipment::getId, e -> e));
        for (Map<String, Object> group : groups) {
            List<Map<String, Object>> eqList = (List<Map<String, Object>>) group.get("equipments");
            if (eqList == null) continue;
            List<Map<String, Object>> valid = new ArrayList<>();
            for (Map<String, Object> item : eqList) {
                Long id = null;
                Object idObj = item.get("id");
                if (idObj instanceof Number) id = ((Number) idObj).longValue();
                else if (idObj instanceof String) {
                    try { id = Long.parseLong(((String) idObj).trim()); } catch (Exception ignore) {}
                }
                String name = (String) item.get("name");
                // name 反查 id
                if ((id == null || !idMap.containsKey(id)) && name != null) {
                    for (Equipment eq : realEquips) {
                        if (eq.getName().contains(name) || name.contains(eq.getName())) {
                            id = eq.getId();
                            item.put("name", eq.getName());
                            break;
                        }
                    }
                }
                if (id != null && idMap.containsKey(id)) {
                    item.put("id", id);
                    if (item.get("name") == null || ((String)item.get("name")).isBlank()) {
                        item.put("name", idMap.get(id).getName());
                    }
                    valid.add(item);
                } else if (name != null && !name.isBlank()) {
                    valid.add(item);
                }
            }
            group.put("equipments", valid);
        }
    }

    // ========== Mock 降级 ==========

    /**
     * 动态降级：根据需求关键词 + 真实可用设备 拼装推荐方案
     * 不是固定 Mock，每次根据输入动态组合
     */
    private Map<String, Object> buildMockRecommendation(String req) {
        String text = req == null ? "" : req.toLowerCase();

        // 真实可用设备
        List<Equipment> all = equipmentMapper.selectList(
                new LambdaQueryWrapper<Equipment>()
                        .in(Equipment::getStatus, "IDLE", "WORKING"));

        // 关键词 → 匹配规则
        record Tag(String label, java.util.function.Predicate<String> match, String role) {}
        List<Tag> tags = List.of(
                new Tag("离心/分离", t -> t.contains("离心") || t.contains("分离") || t.contains("沉降") || t.contains("蛋白"), "样品分离"),
                new Tag("PCR/扩增", t -> t.contains("pcr") || t.contains("扩增") || t.contains("基因") || t.contains("核酸"), "核酸扩增"),
                new Tag("显微镜", t -> t.contains("显微") || t.contains("镜") || t.contains("成像"), "观察成像"),
                new Tag("培养/CO2", t -> t.contains("培养") || t.contains("co2") || t.contains("孵箱"), "细胞培养"),
                new Tag("电泳/凝胶", t -> t.contains("电泳") || t.contains("凝胶") || t.contains("dna") || t.contains("rna"), "凝胶检测"),
                new Tag("无菌/超净", t -> t.contains("超净") || t.contains("无菌") || t.contains("操作台"), "无菌操作"),
                new Tag("光谱/酶标", t -> t.contains("光谱") || t.contains("分光") || t.contains("酶标"), "光谱分析"),
                new Tag("超声/破碎", t -> t.contains("超声") || t.contains("粉碎") || t.contains("破碎"), "样品破碎")
        );

        List<String> matchedLabels = tags.stream()
                .filter(tag -> tag.match.test(text))
                .map(Tag::label).toList();

        if (matchedLabels.isEmpty()) {
            matchedLabels = List.of("基础实验");
        }

        // 从真实设备里挑匹配的
        List<Map<String, Object>> equipments = new ArrayList<>();
        for (Tag tag : tags) {
            if (!matchedLabels.contains(tag.label)) continue;
            Equipment picked = all.stream()
                    .filter(e -> tag.match.test(e.getName().toLowerCase() + " " + (e.getModel() != null ? e.getModel().toLowerCase() : "")))
                    .findFirst().orElse(null);
            if (picked == null) continue;
            // 查同名称有几台可用
            long count = all.stream().filter(e -> e.getName().equals(picked.getName())).count();
            Map<String, Object> item = new HashMap<>();
            item.put("id", picked.getId());
            item.put("name", picked.getName());
            item.put("count", Math.max(1, (int) count));
            item.put("role", tag.role);
            equipments.add(item);
        }

        // 如果还是空，兜底前 3 台
        if (equipments.isEmpty()) {
            all.stream().limit(3).forEach(e -> {
                Map<String, Object> item = new HashMap<>();
                item.put("id", e.getId());
                item.put("name", e.getName());
                item.put("count", 1);
                item.put("role", "通用实验");
                equipments.add(item);
            });
        }

        // 组装 1-2 个方案
        List<Map<String, Object>> groups = new ArrayList<>();
        Map<String, Object> g1 = new HashMap<>();
        g1.put("name", matchedLabels.size() <= 1 ? "基础方案" : matchedLabels.get(0) + " 方案");
        g1.put("reason", "根据关键词匹配到 " + matchedLabels.size() + " 类实验需求");
        g1.put("equipments", equipments.size() > 4 ? equipments.subList(0, 4) : equipments);
        groups.add(g1);

        if (equipments.size() > 4) {
            Map<String, Object> g2 = new HashMap<>();
            g2.put("name", "扩展方案");
            g2.put("reason", "补充更多设备以覆盖完整实验流程");
            g2.put("equipments", equipments.subList(4, equipments.size()));
            groups.add(g2);
        }

        Map<String, Object> result = new HashMap<>();
        result.put("aiPowered", false);
        result.put("summary", "AI 暂不可用，已基于现有设备分类为你匹配到 " + matchedLabels.size() + " 类需求");
        result.put("equipmentGroups", groups);
        result.put("scheduleSuggestions", List.of(
                Map.of("label", "建议安排在上午或下午连续时段", "reason", "减少设备切换等待")
        ));
        return result;
    }
}
