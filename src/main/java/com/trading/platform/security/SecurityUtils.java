package com.trading.platform.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;

public class SecurityUtils {

    public static String getCurrentUserEmail() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if(authentication==null ||!authentication.isAuthenticated()) {
            throw new RuntimeException("No authenticated User found");
        }
        Object principal = authentication.getPrincipal();
        if(principal instanceof UserDetails) {
            return ((UserDetails)principal).getUsername();

        }
        return principal.toString();

    }
}
