package org.zch.agent.user.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Result;
import org.apache.ibatis.annotations.Results;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import org.zch.agent.user.domain.UserAccount;

@Mapper
public interface UserAccountMapper {

    @Select("select user_id, username, password_hash, monthly_token_limit, used_tokens from user_account where username = #{username}")
    @Results(id = "userAccountResultMap", value = {
            @Result(property = "userId", column = "user_id", id = true),
            @Result(property = "username", column = "username"),
            @Result(property = "passwordHash", column = "password_hash"),
            @Result(property = "monthlyTokenLimit", column = "monthly_token_limit"),
            @Result(property = "usedTokens", column = "used_tokens")
    })
    UserAccount findByUsername(String username);

    @Select("select user_id, username, password_hash, monthly_token_limit, used_tokens from user_account where user_id = #{userId}")
    @Results(id = "userAccountByIdResultMap", value = {
            @Result(property = "userId", column = "user_id", id = true),
            @Result(property = "username", column = "username"),
            @Result(property = "passwordHash", column = "password_hash"),
            @Result(property = "monthlyTokenLimit", column = "monthly_token_limit"),
            @Result(property = "usedTokens", column = "used_tokens")
    })
    UserAccount findById(String userId);

    @Insert("insert into user_account(user_id, username, password_hash, monthly_token_limit, used_tokens) " +
            "values (#{userId}, #{username}, #{passwordHash}, #{monthlyTokenLimit}, #{usedTokens})")
    int insert(UserAccount account);

    @Update("update user_account set used_tokens = used_tokens + #{tokensUsed}, updated_at = now() " +
            "where user_id = #{userId} and used_tokens + #{tokensUsed} <= monthly_token_limit")
    int incrementUsedTokens(@Param("userId") String userId, @Param("tokensUsed") long tokensUsed);
}

