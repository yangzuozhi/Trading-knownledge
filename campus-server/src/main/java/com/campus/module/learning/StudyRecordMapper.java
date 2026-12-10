package com.campus.module.learning;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import java.util.List;
import java.util.Map;

public interface StudyRecordMapper extends BaseMapper<StudyRecord> {

    @Select("SELECT * FROM study_record WHERE user_id=#{userId} AND textbook_id=#{tbId} " +
            "AND chapter_id IS NULL LIMIT 1")
    StudyRecord selectMain(@Param("userId") long userId, @Param("tbId") long tbId);
}
