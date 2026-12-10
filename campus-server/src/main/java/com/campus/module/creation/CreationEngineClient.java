package com.campus.module.creation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.function.Consumer;

/**
 * 创作引擎客户端：调起 Python 引擎（edge-tts 语音合成 + LibreOffice/PyMuPDF 渲染 + ffmpeg 装配）。
 * 进度通过 stdout JSON 行回传，结果行以 __RESULT__ 前缀标记。
 */
@Component
public class CreationEngineClient {

    private static final Logger log = LoggerFactory.getLogger(CreationEngineClient.class);
    private static final String RESULT_MARK = "__RESULT__";

    private final String pythonBin;
    private final String engineDir;
    private final ObjectMapper om = new ObjectMapper();

    public CreationEngineClient(@Value("${campus.creation.python:python3}") String pythonBin,
                                @Value("${campus.creation.engine-dir:/workspace/campus-platform/engine}") String engineDir) {
        this.pythonBin = pythonBin;
        this.engineDir = engineDir;
    }

    /** 快速解析文档结构（预览用），失败返回 null。 */
    public JsonNode parse(Path file, String fileType) {
        try {
            Process p = new ProcessBuilder(pythonBin, "-m", "creator.cli", "parse",
                    "--file", file.toString(), "--type", fileType)
                    .directory(Path.of(engineDir).toFile())
                    .redirectErrorStream(false)
                    .start();
            try (var reader = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line.startsWith(RESULT_MARK)) {
                        return om.readTree(line.substring(RESULT_MARK.length()));
                    }
                }
            }
            p.waitFor();
        } catch (Exception e) {
            log.warn("解析预览失败: {}", e.getMessage());
        }
        return null;
    }

    /** 视频快速体检（只读容器元信息，秒回），失败返回 null。 */
    public JsonNode probe(Path file) {
        try {
            Process p = new ProcessBuilder(pythonBin, "-m", "creator.cli", "probe",
                    "--file", file.toString())
                    .directory(Path.of(engineDir).toFile())
                    .redirectErrorStream(false)
                    .start();
            try (var reader = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line.startsWith(RESULT_MARK)) {
                        return om.readTree(line.substring(RESULT_MARK.length()));
                    }
                }
            }
            p.waitFor();
        } catch (Exception e) {
            log.warn("视频探测失败: {}", e.getMessage());
        }
        return null;
    }

    /**
     * 执行完整创作任务。job = 任务参数（含 srcFile/outDir/urlPrefix）。
     * onProgress 接收 {stage,progress,text}；返回结果 JSON 或 null。
     */
    public JsonNode build(Map<String, Object> job, Consumer<Map<String, Object>> onProgress) {
        Path jobFile = null;
        try {
            Path tmp = Files.createTempDirectory("creation-job");
            jobFile = tmp.resolve("job.json");
            om.writeValue(jobFile.toFile(), job);

            ProcessBuilder pb = new ProcessBuilder(pythonBin, "-m", "creator.cli", "build",
                    "--job", jobFile.toString());
            pb.directory(Path.of(engineDir).toFile());
            pb.redirectErrorStream(false);
            Process p = pb.start();

            try (var reader = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                JsonNode result = null;
                while ((line = reader.readLine()) != null) {
                    if (line.startsWith(RESULT_MARK)) {
                        result = om.readTree(line.substring(RESULT_MARK.length()));
                        continue;
                    }
                    try {
                        Map<String, Object> evt = om.readValue(line, Map.class);
                        if (onProgress != null && evt.containsKey("stage")) {
                            onProgress.accept(evt);
                        }
                    } catch (Exception ignored) {
                        // 非 JSON 行（告警等）忽略
                    }
                }
                p.waitFor();
                return result;
            }
        } catch (Exception e) {
            log.error("创作引擎执行失败", e);
            return null;
        } finally {
            if (jobFile != null) {
                try {
                    Files.deleteIfExists(jobFile);
                    Files.deleteIfExists(jobFile.getParent());
                } catch (Exception ignored) {
                }
            }
        }
    }
}
