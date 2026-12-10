package com.campus.module.learning;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import java.util.List;

public interface StudyPathMapper extends BaseMapper<StudyPath> {

    @Select("SELECT * FROM study_path WHERE role_code=#{roleCode} ORDER BY stage_no ASC")
    List<StudyPath> pathOf(@Param("roleCode") String roleCode);
}
