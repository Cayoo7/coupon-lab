package com.example.couponlab.mapper;

import com.example.couponlab.entity.ClaimTask;
import org.apache.ibatis.annotations.*;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface ClaimTaskMapper {

    @Insert("""
    INSERT INTO claim_task(
        activity_id, user_id, request_key, status
    ) VALUES (
        #{activityId}, #{userId}, #{requestKey}, 'PENDING'
    )
    """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(ClaimTask task);

    @Select("""
    SELECT id, activity_id, user_id, request_key, status,
           error_message, created_at, updated_at
    FROM claim_task
    WHERE id = #{id}
    """)
    @Results(id = "claimTaskResultMap", value = {
            @Result(property = "id", column = "id", id = true),
            @Result(property = "activityId", column = "activity_id"),
            @Result(property = "userId", column = "user_id"),
            @Result(property = "requestKey", column = "request_key"),
            @Result(property = "status", column = "status"),
            @Result(property = "errorMessage", column = "error_message"),
            @Result(property = "createdAt", column = "created_at"),
            @Result(property = "updatedAt", column = "updated_at")
    })
    ClaimTask findById(@Param("id") Long id);

    @Select("""
    SELECT id, activity_id, user_id, request_key, status,
           error_message, created_at, updated_at
    FROM claim_task
    WHERE user_id = #{userId}
      AND request_key = #{requestKey}
    """)
    @ResultMap("claimTaskResultMap")
    ClaimTask findByUserAndRequestKey(
            @Param("userId") Long userId,
            @Param("requestKey") String requestKey
    );

    @Update("""
        UPDATE claim_task
        SET status = 'PROCESSING', error_message = NULL
        WHERE id = #{id} AND status = 'PENDING'
        """)
    int markProcessing(@Param("id") Long id);

    @Update("""
        UPDATE claim_task
        SET status = 'SUCCESS', error_message = NULL
        WHERE id = #{id}
        """)
    int markSuccess(@Param("id") Long id);

    @Update("""
        UPDATE claim_task
        SET status = 'FAILED', error_message = #{message}
        WHERE id = #{id}
        """)
    int markFailed(
            @Param("id") Long id,
            @Param("message") String message
    );
}
