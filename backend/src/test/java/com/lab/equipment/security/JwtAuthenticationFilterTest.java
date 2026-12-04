package com.lab.equipment.security;

import com.lab.equipment.entity.SysUser;
import com.lab.equipment.mapper.SysUserMapper;
import com.lab.equipment.security.filter.JwtAuthenticationFilter;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class JwtAuthenticationFilterTest {
    @Mock JwtUtil jwtUtil;
    @Mock SysUserMapper userMapper;
    @Mock FilterChain chain;
    @InjectMocks JwtAuthenticationFilter filter;
    MockHttpServletRequest request;
    MockHttpServletResponse response;

    @BeforeEach
    void prepareRequest() {
        SecurityContextHolder.clearContext();
        request = new MockHttpServletRequest("GET", "/api/users");
        request.addHeader("Authorization", "Bearer test-token");
        response = new MockHttpServletResponse();
    }

    @AfterEach
    void clearAuthentication() { SecurityContextHolder.clearContext(); }

    @ParameterizedTest
    @CsvSource({"SYS_ADMIN,STUDENT", "ADMIN,TEACHER", "STUDENT,ADMIN"})
    void roleChangesRejectOldTokenBeforeController(String tokenRole, String currentRole) throws Exception {
        validToken(tokenRole);
        when(userMapper.selectById(1L)).thenReturn(user(currentRole, "ACTIVE"));
        filter.doFilter(request, response, chain);
        assertRejected();
    }

    @ParameterizedTest
    @CsvSource({"STUDENT,ACTIVE", "TEACHER,ACTIVE", "ADMIN,ACTIVE", "SYS_ADMIN,ACTIVE", "STUDENT,DISABLED"})
    void unchangedRoleAuthenticatesAndPreservesExistingStatusPolicy(String role, String status) throws Exception {
        validToken(role);
        when(userMapper.selectById(1L)).thenReturn(user(role, status));
        filter.doFilter(request, response, chain);
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        assertNotNull(authentication);
        assertEquals(1L, authentication.getPrincipal());
        assertEquals("ROLE_" + role, authentication.getAuthorities().iterator().next().getAuthority());
        verify(chain).doFilter(request, response);
        assertEquals(200, response.getStatus());
    }

    @Test
    void deletedUserCannotReuseToken() throws Exception {
        validToken("ADMIN");
        filter.doFilter(request, response, chain);
        assertRejected();
    }

    @Test
    void missingRoleCannotAuthenticate() throws Exception {
        validToken("ADMIN");
        when(userMapper.selectById(1L)).thenReturn(user(null, "ACTIVE"));
        filter.doFilter(request, response, chain);
        assertRejected();
    }

    @Test
    void lookupFailureDoesNotGrantCachedRole() throws Exception {
        validToken("ADMIN");
        when(userMapper.selectById(1L)).thenThrow(new IllegalStateException("database unavailable"));
        filter.doFilter(request, response, chain);
        assertRejected();
    }

    @Test
    void invalidTokenNeverLoadsUserOrAuthenticates() throws Exception {
        filter.doFilter(request, response, chain);
        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verifyNoInteractions(userMapper);
        verify(chain).doFilter(request, response);
    }

    @Test
    void anonymousRequestsKeepExistingLoginFlow() throws Exception {
        request.removeHeader("Authorization");
        filter.doFilter(request, response, chain);
        verifyNoInteractions(jwtUtil, userMapper);
        verify(chain).doFilter(request, response);
    }

    private void validToken(String role) {
        when(jwtUtil.validateToken("test-token")).thenReturn(true);
        when(jwtUtil.getUserId("test-token")).thenReturn(1L);
        when(jwtUtil.getRole("test-token")).thenReturn(role);
    }

    private SysUser user(String role, String status) {
        SysUser user = new SysUser();
        user.setId(1L);
        user.setUsername("test-user");
        user.setRole(role);
        user.setStatus(status);
        return user;
    }

    private void assertRejected() throws Exception {
        assertEquals(401, response.getStatus());
        assertTrue(response.getContentAsString().contains("\"code\":401"));
        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verifyNoInteractions(chain);
    }
}
