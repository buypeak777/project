package com.buypeak.portal.subscription;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
interface SubscriptionMapper {
    @Select("SELECT id FROM portal_user WHERE email = #{email}")
    Long findUser(String email);

    @Select("SELECT id FROM portal_user WHERE email = #{email} FOR UPDATE")
    Long lockUser(String email);

    @Select("SELECT pages_subscription_id FROM portal_subscription WHERE user_id = #{userId}")
    String findBinding(long userId);

    @Insert("INSERT INTO portal_subscription (user_id, pages_subscription_id) VALUES (#{userId}, #{subscriptionId})")
    void bind(@Param("userId") long userId, @Param("subscriptionId") String subscriptionId);
}
