package com.ecommerce.security;

import com.ecommerce.auth.entity.RoleEntity;
import com.ecommerce.auth.entity.UserEntity;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Component
public class SecurityUtils {

    public static final String ACTING_ROLE_HEADER = "X-Acting-Role";

    public UserEntity getCurrentUser() {

        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();

        return (UserEntity) authentication.getPrincipal();
    }

    public UserEntity getCurrentUserOrNull() {
        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null || !authentication.isAuthenticated()) {
            return null;
        }

        Object principal = authentication.getPrincipal();
        if (principal instanceof UserEntity user) {
            return user;
        }

        return null;
    }

    /**
     * Resolves the active operating role ("CUSTOMER", "SELLER", or "ADMIN")
     * from the X-Acting-Role header, verified against the user's actual granted roles.
     */
    public String getActingRole() {
        UserEntity user = getCurrentUserOrNull();
        if (user == null) {
            return "GUEST";
        }

        ServletRequestAttributes attrs =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        String requestedRole = null;
        if (attrs != null) {
            HttpServletRequest request = attrs.getRequest();
            String header = request.getHeader(ACTING_ROLE_HEADER);
            if (header != null && !header.isBlank()) {
                requestedRole = header.trim().toUpperCase();
            }
        }

        if ("SELLER".equals(requestedRole) && hasRole(user, RoleEntity.Role.ROLE_SELLER)) {
            return "SELLER";
        }
        if ("ADMIN".equals(requestedRole) && hasRole(user, RoleEntity.Role.ROLE_ADMIN)) {
            return "ADMIN";
        }
        if ("CUSTOMER".equals(requestedRole)) {
            return "CUSTOMER";
        }

        // Default fallback when header is absent
        if (hasRole(user, RoleEntity.Role.ROLE_ADMIN)) {
            return "ADMIN";
        }
        return "CUSTOMER";
    }

    public boolean isActingAsSeller() {
        return "SELLER".equals(getActingRole());
    }

    public boolean isActingAsAdmin() {
        return "ADMIN".equals(getActingRole());
    }

    private boolean hasRole(UserEntity user, RoleEntity.Role role) {
        return user.getRoles() != null && user.getRoles().stream()
                .anyMatch(r -> r.getName() == role);
    }
}
