package com.teamafterschool.afterschool.domain.auth.service;

import com.teamafterschool.afterschool.domain.auth.dto.LoginResult;
import com.teamafterschool.afterschool.domain.auth.dto.ReissueResult;
import com.teamafterschool.afterschool.domain.auth.dto.StudentLoginRequest;
import com.teamafterschool.afterschool.domain.auth.repository.RefreshTokenRepository;
import com.teamafterschool.afterschool.domain.user.entity.Role;
import com.teamafterschool.afterschool.domain.user.entity.StudentEntity;
import com.teamafterschool.afterschool.domain.user.repository.StudentRepository;
import com.teamafterschool.afterschool.global.exception.BusinessException;
import com.teamafterschool.afterschool.global.exception.ErrorCode;
import com.teamafterschool.afterschool.global.security.AccessTokenBlacklist;
import com.teamafterschool.afterschool.global.security.AuthUser;
import com.teamafterschool.afterschool.global.security.jwt.AccessTokenClaims;
import com.teamafterschool.afterschool.global.security.jwt.JwtAuthenticationException;
import com.teamafterschool.afterschool.global.security.jwt.JwtProvider;
import com.teamafterschool.afterschool.global.security.jwt.RefreshTokenClaims;
import java.util.Optional;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@Transactional(readOnly = true)
public class AuthService {

    private final StudentRepository studentRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtProvider jwtProvider;
    private final AccessTokenBlacklist accessTokenBlacklist;

    // 계정이 없을 때 비교할 해시. 실제 비밀번호와 같은 인코더로 만들어 BCrypt cost가 같다.
    private final String dummyPasswordHash;

    public AuthService(StudentRepository studentRepository,
                       RefreshTokenRepository refreshTokenRepository,
                       PasswordEncoder passwordEncoder,
                       JwtProvider jwtProvider,
                       AccessTokenBlacklist accessTokenBlacklist) {
        this.studentRepository = studentRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtProvider = jwtProvider;
        this.accessTokenBlacklist = accessTokenBlacklist;
        this.dummyPasswordHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    public LoginResult loginStudent(StudentLoginRequest request) {
        if (request.studentNumber() == null || request.password() == null || request.name() == null) {
            throw invalidCredentials();
        }
        Optional<StudentEntity> found = studentRepository.findByStudentNumber(request.studentNumber());
        if (found.isEmpty()) {
            // 학번 존재 여부가 응답 시간으로 드러나지 않도록 계정이 없어도 BCrypt 비교를 수행한다.
            passwordEncoder.matches(request.password(), dummyPasswordHash);
            throw invalidCredentials();
        }
        StudentEntity student = found.get();
        // 이름이 틀려도 비밀번호 비교를 먼저 끝내야 실패 경로마다 걸리는 시간이 같다.
        boolean passwordMatches = passwordEncoder.matches(request.password(), student.getPassword());
        boolean nameMatches = request.name().equals(student.getName());
        if (!passwordMatches || !nameMatches) {
            throw invalidCredentials();
        }

        return issueTokens(student.getId(), Role.STUDENT, !student.isInitialized());
    }

    /**
     * 학생·교직원·어드민 공통 로그아웃. claims는 인증 필터가 검증한 액세스 토큰 내용이다.
     * 리프레시 토큰 값이 아니라 세션 ID(sid)로 세션을 끝낸다. 같은 세션에서 재발급이 먼저 반영되어 토큰 값이 바뀌었어도
     * 세션이 끝나고, 다른 기기에서 새로 로그인한 세션(sid가 다름)은 남는다.
     * 세션을 블랙리스트에 올려, 로그아웃과 경합한 재발급이 같은 세션으로 만든 액세스 토큰까지 막는다.
     * 리프레시 토큰을 먼저 지우고 블랙리스트에 올린다.
     * 순서가 반대면 블랙리스트 저장 후 리프레시 삭제가 실패했을 때, 같은 토큰은 이미 막혀 로그아웃을 재시도할 수 없다.
     */
    public void logout(AccessTokenClaims claims) {
        AuthUser user = claims.authUser();
        refreshTokenRepository.deleteIfSessionMatches(user.role(), user.userId(), claims.sessionId());
        accessTokenBlacklist.add(claims.sessionId());
    }

    /**
     * 학생·교직원·어드민 공통 토큰 재발급. 리프레시 토큰도 새로 발급해 저장된 토큰을 교체한다(로테이션).
     * 새 토큰은 기존 세션 ID를 이어받아, 로그아웃이 이 세션을 끝낼 때 함께 무효가 된다.
     * 세션은 사용자당 1개이므로, 저장된 토큰과 다르면(다른 기기에서 다시 로그인, 로그아웃, 이미 교체된 토큰)
     * 요청한 쪽만 다시 로그인하게 하고 저장된 세션은 건드리지 않는다.
     * 실패해도 토큰 쿠키는 지우지 않는다. 실패 응답이 같은 브라우저의 새 로그인 응답보다 늦게 적용되면 새 로그인 쿠키를 지우기 때문이다.
     * Redis 장애는 그대로 전파해 500으로 응답한다.
     */
    public ReissueResult reissue(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new BusinessException(ErrorCode.AUTHENTICATION_REQUIRED);
        }
        RefreshTokenClaims claims;
        try {
            claims = jwtProvider.parseRefreshToken(refreshToken);
        } catch (JwtAuthenticationException e) {
            throw new BusinessException(e.getErrorCode());
        }
        AuthUser user = claims.authUser();

        String newAccessToken = jwtProvider.createAccessToken(user.userId(), user.role(), claims.sessionId());
        String newRefreshToken = jwtProvider.createRefreshToken(user.userId(), user.role(), claims.sessionId());
        if (!refreshTokenRepository.replaceIfMatches(user.role(), user.userId(), refreshToken, newRefreshToken)) {
            throw new BusinessException(ErrorCode.INVALID_TOKEN);
        }
        return new ReissueResult(newAccessToken, newRefreshToken);
    }

    // 로그인마다 새 세션 ID를 만든다. 다른 기기의 로그인과 구분되어, 이전 기기의 로그아웃이 새 세션을 지우지 않는다.
    private LoginResult issueTokens(Long userId, Role role, boolean initialSetupRequired) {
        String sessionId = UUID.randomUUID().toString();
        String accessToken = jwtProvider.createAccessToken(userId, role, sessionId);
        String refreshToken = jwtProvider.createRefreshToken(userId, role, sessionId);
        refreshTokenRepository.save(role, userId, sessionId, refreshToken);
        return new LoginResult(userId, accessToken, refreshToken, initialSetupRequired);
    }

    // 아이디 존재 여부가 드러나지 않도록 아이디 없음과 비밀번호 불일치를 같은 에러로 응답한다.
    private static BusinessException invalidCredentials() {
        return new BusinessException(ErrorCode.INVALID_CREDENTIALS);
    }
}
