package com.campus.module.creation;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.NoArgsConstructor;
import lombok.Data;

/** 创作作品：一次「素材 → 演说词 / 配音 / 讲解视频」的创作任务。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("creation_work")
public class CreationWork {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String workNo;
    private Long materialId;
    private String materialTitle;
    private String title;
    /** 源类型：ppt / doc / pdf / video */
    private String sourceType;
    /** 引擎识别：SLIDES / DOCUMENT / VIDEO */
    private String docKind;
    private String detected;
    /** 画面模式：ORIGINAL 原貌 / SLIDES 重排讲义 */
    private String renderMode;
    /** 演说词来源：GENERATED / ORIGINAL */
    private String scriptSource;
    private String voice;
    private String rate;
    private Integer wantVideo;
    private Integer wantAudio;
    private Integer wantPpt;
    /** PENDING / RUNNING / SUCCESS / FAILED */
    private String status;
    private Integer progress;
    private String stageText;
    private Integer pageCount;
    private Integer durationSec;
    private String videoUrl;
    private String audioUrl;
    private String pptUrl;
    /** 视频解读：文字稿下载地址 */
    private String transcriptUrl;
    /** 视频解读：内容摘要 */
    private String summary;
    /** 视频解读：关键词（逗号分隔） */
    private String keywords;
    private String coverUrl;
    private String errorMsg;
    private Long creator;
    private Integer isDeleted;
    private java.time.LocalDateTime createTime;
    private java.time.LocalDateTime updateTime;
}
