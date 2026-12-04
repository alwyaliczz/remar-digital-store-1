package com.digitalstore.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * CSRF-токен форм витрины (отзыв, оформление заказа) хранится в HTTP-сессии.
 * Если сессии ещё нет, она создаётся в момент отрисовки шаблона — то есть
 * после того, как контейнер уже начал отдавать ответ. Для длинных страниц
 * (например, карточки товара) это приводит к ошибке
 * "Cannot create a session after the response has been committed"
 * и страница обрывается на середине.
 *
 * <p>Поэтому для обычных страниц сессию создаём заранее, до старта
 * рендеринга. Статические ресурсы и служебные файлы фильтр не трогает.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class SessionBootstrapFilter extends OncePerRequestFilter {

    private static final List<String> BINARY_PATH_PREFIXES = List.of(
            "/css/",
            "/js/",
            "/images/",
            "/uploads/",
            "/api/",
            "/actuator/"
    );

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        if (request.getSession(false) == null
                && rendersHtmlPage(request)) {

            request.getSession(true);
        }

        filterChain.doFilter(request, response);
    }

    private boolean rendersHtmlPage(
            HttpServletRequest request
    ) {

        if (!"GET".equalsIgnoreCase(request.getMethod())) {
            return false;
        }

        String path = request.getRequestURI();

        for (String prefix : BINARY_PATH_PREFIXES) {

            if (path.startsWith(prefix)) {
                return false;
            }
        }

        // /sitemap.xml, /robots.txt, /llms.txt и подобные файлы
        return !path.substring(path.lastIndexOf('/')).contains(".");
    }
}
