
package com.digitalstore.controller;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseBody;

@Controller
public class RobotsController {

    private final String baseUrl;

    public RobotsController(
            @Value("${app.site.base-url}") String baseUrl
    ) {
        this.baseUrl = baseUrl.replaceAll("/+$", "");
    }

    @GetMapping(
            value = "/robots.txt",
            produces = MediaType.TEXT_PLAIN_VALUE
    )
    @ResponseBody
    public ResponseEntity<String> robots() {

        String content = """
                User-agent: *
                Disallow: /admin/
                Disallow: /checkout/
                Disallow: /login
                Disallow: /logout

                Sitemap: %s/sitemap.xml
                """.formatted(baseUrl);

        return ResponseEntity.ok()
                .contentType(MediaType.TEXT_PLAIN)
                .body(content);
    }
}
