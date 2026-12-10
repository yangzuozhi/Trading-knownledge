package com.campus.module.media;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface CourseVideoMapper extends BaseMapper<CourseVideo> {

    /** 兜底归档库：第一个未删除的素材库 */
    @Select("SELECT id FROM material_library WHERE is_deleted = 0 ORDER BY id ASC LIMIT 1")
    Long selectFirstLibraryId();
}
