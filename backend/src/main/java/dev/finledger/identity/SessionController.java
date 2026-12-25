package dev.finledger.identity;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import jakarta.servlet.http.HttpServletResponse;

@RestController
public class SessionController {
    @GetMapping("/api/v1/session")
    Map<String,Object> session(@AuthenticationPrincipal Actor actor, CsrfToken csrf, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        Map<String,Object> result = new LinkedHashMap<>();
        result.put("csrfToken", csrf.getToken());
        result.put("user", actor == null ? null : Map.of("id", actor.id(), "login", actor.login(), "role", actor.role()));
        return result;
    }
}
