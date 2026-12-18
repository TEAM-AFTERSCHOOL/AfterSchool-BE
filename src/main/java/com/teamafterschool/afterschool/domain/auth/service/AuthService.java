package com.teamafterschool.afterschool.domain.auth.service;

import com.teamafterschool.afterschool.domain.auth.dto.LoginResult;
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
import com.teamafterschool.afterschool.global.security.jwt.JwtProvider;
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
     * 학생·교직원·어드민 공통 로그아웃. 액세스 토큰은 인증 필터에서 이미 검증됐다.
     * 액세스 토큰은 만료 전까지 블랙리스트로 막고, 리프레시 토큰은 Redis에서 지운다.
     * 리프레시 토큰 쿠키가 있으면 저장된 값과 같을 때만 지워 다른 기기의 세션을 건드리지 않는다.
     * 쿠키가 없는 클라이언트(Swagger 등)는 비교할 값이 없으므로 사용자의 리프레시 토큰을 지운다.
     */
    public void logout(String accessToken, String refreshToken) {
        AccessTokenClaims claims = jwtProvider.parseAccessTokenClaims(accessToken);
        accessTokenBlacklist.add(claims.tokenId(), claims.expiresAt());

        AuthUser user = claims.authUser();
        if (refreshToken == null || refreshToken.isBlank()) {
            refreshTokenRepository.delete(user.role(), user.userId());
        } else {
            refreshTokenRepository.deleteIfMatches(user.role(), user.userId(), refreshToken);
        }
    }

    private LoginResult issueTokens(Long userId, Role role, boolean initialSetupRequired) {
        String accessToken = jwtProvider.createAccessToken(userId, role);
        String refreshToken = jwtProvider.createRefreshToken(userId, role);
        refreshTokenRepository.save(role, userId, refreshToken);
        return new LoginResult(userId, accessToken, refreshToken, initialSetupRequired);
    }

    // 아이디 존재 여부가 드러나지 않도록 아이디 없음과 비밀번호 불일치를 같은 에러로 응답한다.
    private static BusinessException invalidCredentials() {
        return new BusinessException(ErrorCode.INVALID_CREDENTIALS);
    }
}
