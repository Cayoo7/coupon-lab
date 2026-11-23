package com.example.couponlab.mapper;

import com.example.couponlab.entity.Activity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface ActivityMapper {
    Activity findById(@Param("id") Long id);

    int insert(Activity activity);

    int decreaseStock(@Param("id") Long activityId);
}