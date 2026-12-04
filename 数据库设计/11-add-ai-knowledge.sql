-- =============================================================================
-- v3.9 AI 本地知识库：建表 + 本科毕设演示用基础知识
-- 使用说明：01-init.sql 新建数据库时已包含表结构；历史数据库执行本脚本。
-- 初始化内容是保守的通用知识模板，管理员可在「AI 知识库」页面继续校对和维护。
-- =============================================================================

USE lab_equipment;

CREATE TABLE IF NOT EXISTS ai_knowledge (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    category        VARCHAR(50)  NOT NULL COMMENT 'EQUIPMENT_OPERATION / TROUBLESHOOTING / SAFETY_RULE / MAINTENANCE / REAGENT_INFO',
    title           VARCHAR(200) NOT NULL COMMENT '知识标题',
    keywords        VARCHAR(500)          COMMENT '检索关键词，逗号分隔',
    content         TEXT         NOT NULL COMMENT '经过管理员确认的知识正文',
    equipment_id    BIGINT                COMMENT '可选关联设备',
    source_name     VARCHAR(200)          COMMENT '知识来源名称',
    source_url      VARCHAR(500)          COMMENT '知识来源网址',
    enabled         TINYINT(1)   NOT NULL DEFAULT 1 COMMENT '1 启用 / 0 停用',
    create_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted         TINYINT(1)   NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_knowledge_category_enabled (category, enabled),
    KEY idx_knowledge_equipment (equipment_id),
    CONSTRAINT fk_knowledge_equipment FOREIGN KEY (equipment_id) REFERENCES equipment(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='AI 本地知识库';

-- 设备操作知识（10 条）
INSERT INTO ai_knowledge (category, title, keywords, content, equipment_id, source_name) VALUES
('EQUIPMENT_OPERATION', '离心机通用操作要点', '离心机,配平,转子,转速,启动', '使用前确认转子安装牢固、离心管完好且管盖闭合。样品必须按转子轴心对称放置并保证对称位置质量接近。关紧机盖后再设置转速、时间和温度。运行中不得移动设备或强行开盖；完全停转后方可取出样品。具体最高转速和适配离心管以对应型号说明书为准。', (SELECT MIN(id) FROM equipment WHERE name LIKE '%离心机%'), '实验室知识库初始化模板'),
('EQUIPMENT_OPERATION', 'PCR仪基本操作流程', 'PCR,扩增,程序,温度,反应管', '确认反应管或反应板与仪器兼容，样品封膜完整且无明显气泡。按实验方案设置预变性、循环中的变性/退火/延伸以及终延伸步骤。核对温度、时间、循环数和反应体积后再启动。运行结束后等待热盖和模块温度下降，再取出样品并清洁台面。', (SELECT MIN(id) FROM equipment WHERE name LIKE '%PCR%'), '实验室知识库初始化模板'),
('EQUIPMENT_OPERATION', '荧光定量PCR仪上机注意事项', '荧光定量PCR,qPCR,荧光通道,封膜,气泡', '上机前确认所用荧光染料与检测通道匹配，反应板封膜平整、无破损，管壁和板底无污染。短暂离心去除气泡后再放入仪器。程序设置完成后核对样品布局、被动参比和采集步骤。不得在运行中打开热盖。', (SELECT MIN(id) FROM equipment WHERE name LIKE '%荧光定量%PCR%'), '实验室知识库初始化模板'),
('EQUIPMENT_OPERATION', '光学显微镜基本操作', '显微镜,物镜,载玻片,调焦,观察', '先使用低倍物镜寻找目标并完成粗调焦，再逐步切换高倍物镜并使用细调焦。移动载玻片时避免物镜碰撞样品。需要使用镜油时仅在指定油镜上使用。观察结束后取下载玻片，将低倍物镜转回光路，降低载物台，关闭光源并罩好防尘罩。', (SELECT MIN(id) FROM equipment WHERE name LIKE '%显微镜%'), '实验室知识库初始化模板'),
('EQUIPMENT_OPERATION', '共聚焦显微镜使用原则', '共聚焦,激光,荧光,成像,物镜', '使用前确认已完成设备培训。按规定顺序启动控制系统、显微镜和激光模块，选择与荧光标记匹配的激发波长。先用低功率寻找样品，再逐步调整激光功率和增益，避免长时间强光照射导致荧光淬灭。数据保存后按实验室规定关闭激光和系统。', (SELECT MIN(id) FROM equipment WHERE name LIKE '%共聚焦%'), '实验室知识库初始化模板'),
('EQUIPMENT_OPERATION', '电泳设备基本操作', '电泳,凝胶,电压,电极,缓冲液', '确认凝胶、缓冲液和电泳槽适用于当前实验。加样前检查电极连接，运行时盖好安全盖并保持电泳槽外部干燥。接通电源后观察电流和气泡是否正常。需要开盖或调整电泳槽时必须先关闭电源并拔下连接线。', (SELECT MIN(id) FROM equipment WHERE name LIKE '%电泳%'), '实验室知识库初始化模板'),
('EQUIPMENT_OPERATION', '二氧化碳培养箱使用要点', '二氧化碳培养箱,细胞培养,温度,CO2,水盘', '放入样品前确认温度、二氧化碳浓度和湿度已经稳定。开门时间应尽量短，样品之间保留空气流通空间。培养容器外表面应清洁，发生培养物泄漏时按实验室消毒流程立即处理。参数异常且不能恢复时停止放入新样品并通知管理员。', (SELECT MIN(id) FROM equipment WHERE name LIKE '%二氧化碳培养箱%'), '实验室知识库初始化模板'),
('EQUIPMENT_OPERATION', '分析天平称量步骤', '分析天平,称量,校准,去皮,防风门', '开机预热并确认天平水平，称量前检查秤盘清洁。放置称量容器后去皮，关闭防风门，待读数稳定再记录。不得直接把试剂放在秤盘上，不得称量超过量程的物品。挥发性或腐蚀性样品应使用密闭容器。', (SELECT MIN(id) FROM equipment WHERE name='分析天平'), '实验室知识库初始化模板'),
('EQUIPMENT_OPERATION', '台式pH计使用步骤', 'pH计,电极,校准,缓冲液,测量', '使用前检查电极是否完好，并按实验要求使用至少两点标准缓冲液完成校准。测量前用纯水冲洗电极并轻轻吸去表面水分，避免擦拭敏感玻璃膜。待读数稳定后记录结果。测量结束后清洗电极并放回指定保存液中，不可长期干放。', (SELECT MIN(id) FROM equipment WHERE name='台式pH计'), '实验室知识库初始化模板'),
('EQUIPMENT_OPERATION', '压力蒸汽灭菌器操作原则', '灭菌器,高压蒸汽,灭菌,排气,开盖', '仅由经过培训的人员操作。灭菌物品不得堵塞排气通道，密闭容器必须按规范松盖，禁止处理不适合高温高压的物质。程序结束后确认压力已回到安全范围，再缓慢开盖并防止蒸汽烫伤。运行异常时停止使用并联系管理员。', (SELECT MIN(id) FROM equipment WHERE name LIKE '%压力蒸汽灭菌器%'), '实验室知识库初始化模板'),
('EQUIPMENT_OPERATION', '光谱仪通用操作原则', '光谱仪,光谱检测,样品池,基线,预热', '使用前确认样品、容器和检测附件与当前仪器及检测波段兼容。按设备要求完成预热和基线或空白校正，再进行样品检测。样品不得溢出或污染光路和样品仓。具体光源、波长范围和参数设置以对应型号说明书及实验方法为准。', (SELECT MIN(id) FROM equipment WHERE name LIKE '%光谱仪%'), '实验室知识库初始化模板'),
('EQUIPMENT_OPERATION', '拉曼光谱仪激光安全', '拉曼光谱仪,激光,光路,护目镜,安全', '仅由完成培训的人员操作。根据所用激光波长采用规定的防护措施，不得直视激光、反射光或把反光物体随意放入光路。先以较低激光功率测试样品，防止样品受热损坏。光路异常或安全联锁报警时立即停止操作并联系管理员。', (SELECT MIN(id) FROM equipment WHERE name='拉曼光谱仪'), '实验室知识库初始化模板'),
('EQUIPMENT_OPERATION', 'ICP-OES使用安全原则', 'ICP-OES,等离子体,氩气,高温,废液', 'ICP-OES应由经过培训的人员操作。启动前确认排风、氩气供应、冷却和废液收集状态正常，样品前处理和进样溶液符合仪器要求。点火及运行期间不要接触高温区域。发现气路、排风或等离子体异常时按规定停机并联系管理员。', (SELECT MIN(id) FROM equipment WHERE name LIKE '%等离子发射光谱仪%'), '实验室知识库初始化模板'),
('EQUIPMENT_OPERATION', '超纯水机取水注意事项', '超纯水机,取水,水质,电阻率,冲洗', '取水前确认设备状态和水质指标正常，使用洁净容器并避免出水口接触容器或样品。长时间未使用时按设备规定先冲洗再取水。发现水质指标异常、漏水或耗材报警时停止用于关键实验并通知管理员。', (SELECT MIN(id) FROM equipment WHERE name='超纯水机'), '实验室知识库初始化模板'),
('EQUIPMENT_OPERATION', '超声波清洗器安全操作', '超声波清洗器,清洗,液位,空载,易燃溶剂', '加入符合设备要求的清洗液并保持规定液位，禁止长时间空载运行。待清洗物品应使用清洗篮，避免直接压在槽底。不得在普通超声波清洗器内直接使用易燃或高挥发性溶剂。运行异常、漏液或明显过热时立即停机。', (SELECT MIN(id) FROM equipment WHERE name='超声波清洗器'), '实验室知识库初始化模板'),
('EQUIPMENT_OPERATION', '超净工作台使用边界', '超净工作台,无菌操作,紫外,气流,生物安全', '使用前后按实验室规定清洁台面并运行送风。操作区物品不宜过多，不得堵塞进风和出风区域。紫外灯开启时人员不得在操作区暴露。超净工作台主要保护样品，不等同于生物安全柜；涉及可能危害人员或环境的生物材料时，应使用符合等级要求的生物安全设施。', (SELECT MIN(id) FROM equipment WHERE name LIKE '%超净工作台%'), '实验室知识库初始化模板');

-- 常见故障处理（7 条）
INSERT INTO ai_knowledge (category, title, keywords, content, equipment_id, source_name) VALUES
('TROUBLESHOOTING', '离心机无法启动的初步检查', '离心机,无法启动,门盖,不转,报错', '先确认电源连接和急停状态，再检查门盖是否完全锁定、转子是否正确安装以及样品是否明显失衡。记录屏幕错误代码并停止反复启动。若门锁、转子或驱动系统仍报错，不得拆卸外壳，应提交报修。', (SELECT MIN(id) FROM equipment WHERE name LIKE '%离心机%'), '实验室知识库初始化模板'),
('TROUBLESHOOTING', '离心机运行时震动或异响', '离心机,震动,异响,不平衡,移位', '立即停止运行，待转子完全静止后检查离心管是否对称配平、转子和适配器是否安装到位、离心管是否破损。重新配平后仍有明显震动、摩擦声或设备移位时，应停止使用并报修。', (SELECT MIN(id) FROM equipment WHERE name LIKE '%离心机%'), '实验室知识库初始化模板'),
('TROUBLESHOOTING', 'PCR扩增结果异常的设备侧检查', 'PCR,无扩增,重复性差,温度异常,扩增曲线', '先核对程序参数、反应板方向、封膜和荧光通道设置，再排除试剂失效、加样错误和污染等实验因素。如果同一模块不同孔持续出现系统性偏差，或仪器提示温控、热盖故障，应保留运行记录并联系管理员校准或报修。', (SELECT MIN(id) FROM equipment WHERE name LIKE '%PCR%'), '实验室知识库初始化模板'),
('TROUBLESHOOTING', '显微镜图像模糊的排查', '显微镜,图像模糊,无图像,镜头,光路', '先确认物镜已正确转入光路、样品方向正确、照明强度适当，再检查镜头表面是否有灰尘或镜油残留。仅使用专用擦镜纸清洁。更换物镜后仍无法清晰成像，或调焦机构异常时，停止操作并联系设备管理员。', (SELECT MIN(id) FROM equipment WHERE name LIKE '%显微镜%'), '实验室知识库初始化模板'),
('TROUBLESHOOTING', '培养箱温度或气体浓度异常', '培养箱,温度异常,CO2异常,报警,气路', '先确认箱门是否关严、设定值是否被修改以及外部气源是否正常。短时间开门会造成参数波动，应等待设备恢复稳定。若报警持续、压力持续下降或出现异常气味，应转移重要样品，关闭相关气源并联系管理员，不得自行拆卸气路。', (SELECT MIN(id) FROM equipment WHERE name LIKE '%培养箱%'), '实验室知识库初始化模板'),
('TROUBLESHOOTING', '电泳时无电流或条带异常', '电泳,无电流,电压,条带弯曲,电极', '先断开电源，再检查导线、电极方向、缓冲液液面和缓冲液配制是否正确。确认凝胶放置方向和样品加样情况。电源持续无输出、出现焦味或异常发热时，应立即停用并报修，不得带电检查内部线路。', (SELECT MIN(id) FROM equipment WHERE name LIKE '%电泳%'), '实验室知识库初始化模板'),
('TROUBLESHOOTING', '超低温冰箱温度报警处理', '超低温冰箱,温度报警,-80℃,断电,样本', '先确认箱门是否关严、近期是否频繁开门以及供电是否正常，记录当前温度和报警代码。减少开门并观察温度恢复趋势。若温度持续升高，应按实验室应急预案转移重要样本并通知管理员，避免自行处理制冷系统。', (SELECT MIN(id) FROM equipment WHERE name LIKE '%超低温冰箱%'), '实验室知识库初始化模板');

-- 设备维护（5 条）
INSERT INTO ai_knowledge (category, title, keywords, content, equipment_id, source_name) VALUES
('MAINTENANCE', '离心机日常维护', '离心机,维护,清洁,转子,腐蚀', '使用后清理腔体和转子中的液体残留，发现样品泄漏时按样品性质完成消毒。定期检查转子、适配器和密封圈是否存在腐蚀、裂纹或变形。转子维护周期和允许使用年限以厂家说明书及实验室台账为准。', (SELECT MIN(id) FROM equipment WHERE name LIKE '%离心机%'), '实验室知识库初始化模板'),
('MAINTENANCE', '显微镜日常维护', '显微镜,维护,镜头,防尘,镜油', '镜头只使用专用擦镜纸和允许的清洁剂。油镜使用后及时清除镜油，保持载物台干燥。关机后将低倍物镜转回光路、降低载物台并加盖防尘罩。不得自行拆卸物镜、光源或精密调焦机构。', (SELECT MIN(id) FROM equipment WHERE name LIKE '%显微镜%'), '实验室知识库初始化模板'),
('MAINTENANCE', '培养箱清洁维护', '培养箱,维护,清洁,消毒,水盘', '定期清洁内胆、搁板和水盘，并按实验室规定使用兼容的消毒剂。清洁前转移样品并关闭设备或进入规定维护模式。避免消毒液进入传感器和气路。维护后确认温度和气体浓度稳定再放回样品。', (SELECT MIN(id) FROM equipment WHERE name LIKE '%培养箱%'), '实验室知识库初始化模板'),
('MAINTENANCE', '实验室冰箱维护', '冰箱,维护,除霜,温度记录,样本', '保持通风口和冷凝区域清洁，按要求记录温度并检查门封。样本分类存放并留出冷空气循环空间。出现明显结霜时按设备规定安排除霜，不得用尖锐工具敲除冰层。重要样本应有备用保存方案。', (SELECT MIN(id) FROM equipment WHERE name LIKE '%冰箱%'), '实验室知识库初始化模板'),
('MAINTENANCE', 'pH电极维护与保存', 'pH计,电极,维护,保存液,校准', '电极使用后用纯水冲洗，并浸入厂家指定的电极保存液。不要长期浸泡在纯水中，也不要让玻璃膜干燥。标准缓冲液受污染或超过有效期后应更换。校准频率根据使用频率和实验要求确定。', (SELECT MIN(id) FROM equipment WHERE name='台式pH计'), '实验室知识库初始化模板');

-- 通用安全规范（4 条）
INSERT INTO ai_knowledge (category, title, keywords, content, source_name) VALUES
('SAFETY_RULE', '实验室个人防护基本要求', '安全,实验服,手套,护目镜,个人防护', '进入实验区域应按风险要求穿实验服，并根据实验内容佩戴手套、护目镜或面屏。实验区域禁止饮食。手套污染后应及时更换，离开实验区域前脱下手套并洗手。具体防护要求以实验室安全制度和样品安全数据为准。', '实验室知识库初始化模板'),
('SAFETY_RULE', '用电设备安全要求', '用电,电源,漏电,湿手,插座', '使用前检查电源线、插头和接地是否完好。不得湿手操作电源，不得私接插线板或超负荷用电。设备出现焦味、冒烟、异常发热或漏电迹象时，应在确保人身安全的前提下切断电源并立即报告。', '实验室知识库初始化模板'),
('SAFETY_RULE', '设备故障处理边界', '故障,拆机,维修,联锁,安全', '普通用户只进行说明书允许的外部检查、清洁和重启。不得拆卸设备外壳、维修高压部件、绕过安全联锁或修改内部校准参数。无法通过安全的基础检查恢复时，应停止使用、张贴状态标识并提交报修。', '实验室知识库初始化模板'),
('SAFETY_RULE', '化学品操作与废弃原则', '化学品,试剂,通风橱,废液,安全数据表', '使用化学品前应阅读标签和安全数据表，确认个人防护、通风和储存要求。挥发性、有毒或腐蚀性试剂按规定在通风设施中操作。废液和固体废物按类别收集，不得混合不相容废物或直接排入下水道。', '实验室知识库初始化模板');

-- 试剂使用及保存说明（6 条）
INSERT INTO ai_knowledge (category, title, keywords, content, source_name) VALUES
('REAGENT_INFO', '试剂保存的一般原则', '试剂,保存,温度,避光,有效期', '试剂应按照原包装标签和安全数据表规定的温度、避光、防潮及通风条件保存。分装容器必须标注名称、浓度、配制日期、有效期和责任人。发现标签缺失、性状异常或超过有效期时，不应继续使用。', '实验室知识库初始化模板'),
('REAGENT_INFO', '需要冷藏或冷冻试剂的管理', '冷藏,冷冻,4℃,-20℃,-80℃,冻融', '按试剂标签规定选择冷藏或冷冻条件，避免仅凭经验改变保存温度。对不耐反复冻融的试剂应按单次用量分装。取用后尽快放回规定温度环境，并记录对温度敏感试剂的异常暴露情况。', '实验室知识库初始化模板'),
('REAGENT_INFO', '易挥发和有机溶剂保存', '有机溶剂,易挥发,易燃,避光,防火柜', '易挥发或易燃有机溶剂应使用密闭兼容容器，并按安全数据表要求存放于指定安全柜，远离热源、火花和不相容物质。取用时保持良好通风。不得将普通家用冰箱用于保存要求防爆环境的易燃溶剂。', '实验室知识库初始化模板'),
('REAGENT_INFO', '酸碱试剂存放原则', '酸,碱,腐蚀性,试剂柜,二次盛装', '酸性和碱性试剂应按相容性分开存放，并使用耐腐蚀的二次盛装容器。强氧化性酸与有机物等不相容物质应隔离。取用时佩戴相应防护用品，具体储存组合必须以安全数据表为准。', '实验室知识库初始化模板'),
('REAGENT_INFO', '标准缓冲液使用与保存', '缓冲液,pH标准液,校准,污染,有效期', '标准缓冲液应密闭保存并避免交叉污染。校准时倒取少量到洁净容器中使用，用过的液体不得倒回原瓶。开封后按标签规定的期限使用，出现浑浊、沉淀或明显污染时及时更换。', '实验室知识库初始化模板'),
('REAGENT_INFO', '核酸与蛋白相关试剂使用原则', '核酸,蛋白,酶,试剂,冰上操作,分装', '酶和温度敏感试剂应按产品标签保存，使用时尽量缩短离开规定温度环境的时间。建议按实验用量分装，减少反复冻融。使用洁净耗材并避免不同批次或不同用途试剂交叉污染；具体温度和有效期以产品说明书为准。', '实验室知识库初始化模板');

SELECT category, COUNT(*) AS knowledge_count
FROM ai_knowledge
WHERE deleted = 0
GROUP BY category
ORDER BY category;
