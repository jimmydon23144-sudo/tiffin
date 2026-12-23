package com.tiffinhub.config;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.security.MessageDigest;
import java.util.Base64;
import static java.nio.charset.StandardCharsets.UTF_8;

@Controller
@Profile("clientdemo")
public class ClientDemo extends OncePerRequestFilter {
    private final byte[] expected;
    public ClientDemo(@Value("${DEMO_PASSWORD}") String password) {
        if (password.isBlank() || password.length()<16) throw new IllegalArgumentException("Set DEMO_PASSWORD to at least 16 characters");
        expected = ("Basic "+Base64.getEncoder().encodeToString(("client:"+password).getBytes(UTF_8))).getBytes(UTF_8);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws IOException, ServletException {
        res.setHeader("Cache-Control","private, no-store");
        res.setHeader("X-Robots-Tag","noindex, nofollow");
        res.setHeader("X-Frame-Options","DENY");
        String auth = req.getHeader("Authorization");
        if (!"/healthz".equals(req.getRequestURI()) &&
                (auth==null || !MessageDigest.isEqual(expected,auth.getBytes(UTF_8)))) {
            res.setHeader("WWW-Authenticate","Basic realm=\"Tiffin Hub client demo\", charset=\"UTF-8\"");
            res.setStatus(401);
            return;
        }
        chain.doFilter(req,res);
    }

    @GetMapping("/healthz") @ResponseBody
    String health() { return "ok"; }

    @GetMapping({"/","/{slug:[a-zA-Z0-9_-]+}","/{slug:[a-zA-Z0-9_-]+}/admin"})
    String index() { return "forward:/index.html"; }
}
