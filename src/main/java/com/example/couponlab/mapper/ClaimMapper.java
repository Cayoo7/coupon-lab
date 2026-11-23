package com.example.couponlab.mapper;

import com.example.couponlab.entity.ClaimRecord;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Result;
import org.apache.ibatis.annotations.Results;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.ResultMap;

@Mapper
public interface ClaimMapper {

    @Insert("""
        INSERT INTO claim_record (activity_id, user_id, request_key)
        VALUES (#{activityId}, #{userId}, #{requestKey})
        """)
    int insert(
            @Param("activityId") Long activityId,
            @Param("userId") Long userId,
            @Param("requestKey") String requestKey
    );

    @Results(id = "claimRecordResultMap", value = {
            @Result(property = "id", column = "id", id = true),
            @Result(property = "activityId", column = "activity_id"),
            @Result(property = "userId", column = "user_id"),
            @Result(property = "requestKey", column = "request_key"),
            @Result(property = "createdAt", column = "created_at")
    })
    @Select("""
        SELECT id, activity_id, user_id, request_key, created_at
        FROM claim_record
        WHERE activity_id = #{activityId}
          AND user_id = #{userId}
        """)
    ClaimRecord findByActivityAndUser(
            @Param("activityId") Long activityId,
            @Param("userId") Long userId
    );

    @ResultMap("claimRecordResultMap")
    @Select("""
    SELECT id, activity_id, user_id, request_key, created_at
    FROM claim_record
    WHERE user_id = #{userId}
      AND request_key = #{requestKey}
    """)
    ClaimRecord findByUserAndRequestKey(
            @Param("userId") Long userId,
            @Param("requestKey") String requestKey
    );
}
