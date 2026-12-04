package com.lab.equipment;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.core.env.MapPropertySource;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.util.StringUtils;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * 融合大语言模型的实验室器材管理系统 —— 后端启动类
 *
 * @author Lab Master
 * @date 2026-09-08
 */
@SpringBootApplication
@MapperScan("com.lab.equipment.mapper")
@EnableScheduling
public class LabEquipmentApplication {

    public static void main(String[] args) {
        // 在网络客户端初始化前遵循操作系统代理；保留 -D 参数显式关闭的选择。
        if (System.getProperty("java.net.useSystemProxies") == null) {
            System.setProperty("java.net.useSystemProxies", "true");
        }
        SpringApplication application = new SpringApplication(LabEquipmentApplication.class);
        application.addInitializers(context -> {
            var environment = context.getEnvironment();
            if (StringUtils.hasText(environment.getProperty("spring.ai.openai.api-key"))) {
                return;
            }

            for (Path keyFile : localKeyFiles()) {
                if (Files.isRegularFile(keyFile)) {
                    try {
                        String key = Files.readString(keyFile, StandardCharsets.UTF_8).trim();
                        if (StringUtils.hasText(key)) {
                            environment.getPropertySources().addFirst(new MapPropertySource(
                                    "localDeepSeekKey", Map.of("spring.ai.openai.api-key", key)));
                            return;
                        }
                    } catch (IOException e) {
                        throw new IllegalStateException("无法读取 DeepSeek 密钥文件：" + keyFile, e);
                    }
                }
            }
        });
        application.run(args);
        System.out.println("================================================");
        System.out.println("  实验室器材管理系统 后端启动成功！");
        System.out.println("  访问地址: http://localhost:8080");
        System.out.println("================================================");
    }

    private static Set<Path> localKeyFiles() {
        Path workingDirectory = Path.of(System.getProperty("user.dir"));
        Set<Path> files = new LinkedHashSet<>();
        files.add(workingDirectory.resolve(".secrets/deepseek.key"));
        files.add(workingDirectory.resolve("backend/.secrets/deepseek.key"));

        String classPath = System.getProperty("java.class.path");
        if (!classPath.contains(File.pathSeparator) && classPath.endsWith(".jar")) {
            Path jarFile = Path.of(classPath);
            if (Files.isRegularFile(jarFile)) {
                files.add(jarFile.toAbsolutePath().getParent().getParent().resolve(".secrets/deepseek.key"));
            }
        }
        return files;
    }
}
