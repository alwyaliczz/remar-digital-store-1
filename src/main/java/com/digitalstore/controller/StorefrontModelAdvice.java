package com.digitalstore.controller;

import com.digitalstore.entity.InfoPage;
import com.digitalstore.entity.MarketplaceLink;
import com.digitalstore.service.CookieNoticeService;
import com.digitalstore.service.CookieNoticeService.CookieNotice;
import com.digitalstore.service.InfoPageService;
import com.digitalstore.service.MarketplaceService;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import java.util.List;

/**
 * Общие данные витрины.
 *
 * <p>Ссылки на маркетплейсы и документы магазина нужны
 * в подвале каждой публичной страницы, а плашка о cookie —
 * на каждой странице вообще. Чтобы не добавлять их в каждый
 * контроллер, они приходят из одного advice. Админка
 * и служебные файлы (карта сайта, llms.txt) запрос в базу
 * не делают.</p>
 */
@ControllerAdvice
public class StorefrontModelAdvice {

    private final MarketplaceService marketplaceService;
    private final InfoPageService infoPageService;
    private final CookieNoticeService cookieNoticeService;

    public StorefrontModelAdvice(
            MarketplaceService marketplaceService,
            InfoPageService infoPageService,
            CookieNoticeService cookieNoticeService
    ) {
        this.marketplaceService = marketplaceService;
        this.infoPageService = infoPageService;
        this.cookieNoticeService = cookieNoticeService;
    }

    @ModelAttribute("marketplaces")
    public List<MarketplaceLink> marketplaces(HttpServletRequest request) {

        if (!isStorefront(request)) {
            return List.of();
        }

        return marketplaceService.getVisibleLinks();
    }

    /**
     * Документы магазина: политика обработки данных
     * и пользовательское соглашение. Ссылки на них стоят
     * только в подвале, в меню их нет.
     */
    @ModelAttribute("legalPages")
    public List<InfoPage> legalPages(HttpServletRequest request) {

        if (!isStorefront(request)) {
            return List.of();
        }

        return infoPageService.getPublishedLegalPages();
    }

    /**
     * Плашка об использовании cookie или {@code null}, если
     * она выключена в настройках сайта.
     */
    @ModelAttribute("cookieNotice")
    public CookieNotice cookieNotice(HttpServletRequest request) {

        if (!isStorefront(request)) {
            return null;
        }

        return cookieNoticeService.getNotice();
    }

    private static boolean isStorefront(HttpServletRequest request) {

        String path = request.getRequestURI();

        if (path == null) {
            return false;
        }

        String contextPath = request.getContextPath();

        if (contextPath != null
                && !contextPath.isEmpty()
                && path.startsWith(contextPath)) {

            path = path.substring(contextPath.length());
        }

        return !path.startsWith("/admin")
                && !path.startsWith("/api")
                && !path.startsWith("/css")
                && !path.startsWith("/js")
                && !path.startsWith("/images")
                && !path.startsWith("/uploads")
                && !path.endsWith(".xml")
                && !path.endsWith(".txt");
    }
}
