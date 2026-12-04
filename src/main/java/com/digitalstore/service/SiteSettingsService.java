
package com.digitalstore.service;

import com.digitalstore.dto.SettingsForm;
import com.digitalstore.entity.SiteSettings;
import com.digitalstore.repository.SiteSettingsRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Locale;

/**
 * Чтение и сохранение настроек сайта.
 *
 * <p>Строка настроек одна. Миграция создаёт её заранее,
 * но сервис умеет создать строку и сам — на случай,
 * если настройки почистили руками.</p>
 */
@Service
public class SiteSettingsService {

    private final SiteSettingsRepository repository;

    public SiteSettingsService(
            SiteSettingsRepository repository
    ) {
        this.repository = repository;
    }

    // ==========================================
    // ЧТЕНИЕ
    // ==========================================

    @Transactional(readOnly = true)
    public SiteSettings getSettings() {
        return repository
                .findById(SiteSettings.SETTINGS_ID)
                .orElseGet(SiteSettingsService::emptySettings);
    }

    @Transactional(readOnly = true)
    public SettingsForm getSettingsForm() {

        SiteSettings settings = getSettings();

        SettingsForm form = new SettingsForm();

        form.setTelegramUrl(settings.getTelegramUrl());
        form.setMaxUrl(settings.getMaxUrl());
        form.setSinceYear(settings.getSinceYear());
        form.setCompletedOrders(settings.getCompletedOrders());
        form.setCookieNoticeEnabled(settings.isCookieNoticeVisible());
        form.setCookieNoticeText(settings.getCookieNoticeText());

        return form;
    }

    // ==========================================
    // СОХРАНЕНИЕ
    // ==========================================

    @Transactional
    public void saveSettings(SettingsForm form) {

        String telegramUrl = normalizeUrl(
                form.getTelegramUrl(),
                "Telegram"
        );

        String maxUrl = normalizeUrl(
                form.getMaxUrl(),
                "MAX"
        );

        SiteSettings settings = repository
                .findById(SiteSettings.SETTINGS_ID)
                .orElseGet(SiteSettingsService::emptySettings);

        settings.setTelegramUrl(telegramUrl);
        settings.setMaxUrl(maxUrl);
        settings.setSinceYear(form.getSinceYear());
        settings.setCompletedOrders(form.getCompletedOrders());
        settings.setCookieNoticeEnabled(
                Boolean.TRUE.equals(form.getCookieNoticeEnabled())
        );
        settings.setCookieNoticeText(
                normalizeNoticeText(form.getCookieNoticeText())
        );
        settings.setUpdatedAt(LocalDateTime.now());

        repository.save(settings);
    }

    // ==========================================
    // ВСПОМОГАТЕЛЬНЫЕ МЕТОДЫ
    // ==========================================

    private static SiteSettings emptySettings() {

        SiteSettings settings = new SiteSettings();

        settings.setId(SiteSettings.SETTINGS_ID);
        settings.setUpdatedAt(LocalDateTime.now());

        return settings;
    }

    /**
     * Пустая ссылка сохраняется как {@code null},
     * а ссылка без http(s) отклоняется: её значение
     * попадает в href и должно быть безопасным.
     */
    static String normalizeUrl(
            String rawUrl,
            String channelName
    ) {

        if (rawUrl == null) {
            return null;
        }

        String value = rawUrl.trim();

        if (value.isEmpty()) {
            return null;
        }

        String lowerCase = value.toLowerCase(Locale.ROOT);

        if (!lowerCase.startsWith("http://")
                && !lowerCase.startsWith("https://")) {

            throw new IllegalArgumentException(
                    "Ссылка " + channelName
                            + " должна начинаться"
                            + " с http:// или https://"
            );
        }

        return value;
    }

    /**
     * Текст уведомления о cookie сохраняется без лишних
     * пробелов по краям, пустой текст — как {@code null}:
     * тогда витрина показывает текст по умолчанию.
     */
    static String normalizeNoticeText(String rawText) {

        if (rawText == null) {
            return null;
        }

        String value = rawText.trim();

        return value.isEmpty() ? null : value;
    }
}
