package com.buypeak.portal.auth;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface AuthMapper {
    record UserRow(long id, String email, String passwordHash) {}
    record CodeRow(String nonce, String codeHash, long sentAt, long expiresAt,
                   long windowStart, int windowCount, int attempts) {}

    @Select("SELECT id, email, password_hash FROM portal_user WHERE email = #{email}")
    UserRow findUser(String email);

    @Select("SELECT id, email, password_hash FROM portal_user WHERE email = #{email} FOR UPDATE")
    UserRow lockUser(String email);

    @Insert("INSERT INTO portal_user (email, password_hash) VALUES (#{email}, #{passwordHash})")
    void createUser(String email, String passwordHash);

    @Update("UPDATE portal_user SET password_hash = #{passwordHash} WHERE id = #{id}")
    void updatePassword(long id, String passwordHash);

    @Insert("""
            INSERT INTO portal_email_code
              (email, purpose, nonce, code_hash, sent_at, expires_at, window_start, window_count, attempts)
            VALUES (#{email}, #{purpose}, '', '', 0, 0, 0, 0, 0)
            ON DUPLICATE KEY UPDATE sent_at = sent_at
            """)
    void ensureCode(String email, String purpose);

    @Select("""
            SELECT nonce, code_hash, sent_at, expires_at, window_start, window_count, attempts
            FROM portal_email_code WHERE email = #{email} AND purpose = #{purpose} FOR UPDATE
            """)
    CodeRow lockCode(String email, String purpose);

    @Update("""
            UPDATE portal_email_code SET nonce = #{nonce}, code_hash = #{hash}, sent_at = #{now},
              expires_at = #{expiresAt}, window_start = #{windowStart}, window_count = #{windowCount}, attempts = 0
            WHERE email = #{email} AND purpose = #{purpose}
            """)
    void storeCode(String email, String purpose, String nonce, String hash, long now,
                   long expiresAt, long windowStart, int windowCount);

    @Update("""
            UPDATE portal_email_code SET attempts = attempts + 1
            WHERE email = #{email} AND purpose = #{purpose}
            """)
    void recordWrongCode(String email, String purpose);

    @Update("""
            UPDATE portal_email_code SET expires_at = 0, code_hash = ''
            WHERE email = #{email} AND purpose = #{purpose} AND nonce = #{nonce}
            """)
    void invalidateCode(String email, String purpose, String nonce);

    @Insert("""
            INSERT INTO portal_session (token_hash, user_id, expires_at)
            VALUES (#{hash}, #{userId}, #{expiresAt})
            """)
    void createSession(String hash, long userId, long expiresAt);

    @Select("""
            SELECT u.id, u.email, u.password_hash FROM portal_user u
            JOIN portal_session s ON s.user_id = u.id
            WHERE s.token_hash = #{hash} AND s.expires_at > #{now}
            """)
    UserRow findSession(String hash, long now);

    @Delete("DELETE FROM portal_session WHERE token_hash = #{hash}")
    void deleteSession(String hash);

    @Delete("DELETE FROM portal_session WHERE user_id = #{userId}")
    void deleteUserSessions(long userId);

    @Delete("DELETE FROM portal_session WHERE expires_at <= #{now} ORDER BY expires_at LIMIT 100")
    void purgeSessions(long now);
}
