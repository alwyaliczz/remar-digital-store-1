
package com.digitalstore.service;

import com.digitalstore.dto.SettingsForm;
import com.digitalstore.entity.SiteSettings;
import com.digitalstore.repository.SiteSettingsRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.mockito.ArgumentCaptor;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SiteSettingsServiceTest {

    private SiteSettingsRepository repository;
    private SiteSettingsService settingsService;

    @BeforeEach
    void setUp() {

        repository = mock(SiteSettingsRepository.class);

        settingsService = new SiteSettingsService(repository);

        when(repository.save(any(SiteSettings.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void savesTrimmedLinksAndUpdateTime() {

        when(repository.findById(SiteSettings.SETTINGS_ID))
                .thenReturn(Optional.of(existingSettings()));

        SettingsForm form = new SettingsForm();

        form.setTelegramUrl("  https://t.me/remar_support  ");
        form.setMaxUrl("https://max.ru/remar");

        settingsService.saveSettings(form);

        SiteSettings saved = captureSaved();

        assertThat(saved.getTelegramUrl())
                .isEqualTo("https://t.me/remar_support");

        assertThat(saved.getMaxUrl())
                .isEqualTo("https://max.ru/remar");

        assertThat(saved.getUpdatedAt()).isNotNull();
    }

    @Test
    void storesBlankLinkAsNull() {

        when(repository.findById(SiteSettings.SETTINGS_ID))
                .thenReturn(Optional.of(existingSettings()));

        SettingsForm form = new SettingsForm();

        form.setTelegramUrl("   ");
        form.setMaxUrl(null);

        settingsService.saveSettings(form);

        SiteSettings saved = captureSaved();

        assertThat(saved.getTelegramUrl()).isNull();
        assertThat(saved.getMaxUrl()).isNull();
    }

    @Test
    void rejectsLinkWithoutHttpScheme() {

        SettingsForm form = new SettingsForm();

        form.setTelegramUrl("t.me/remar_support");

        assertThatThrownBy(() -> settingsService.saveSettings(form))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Telegram")
                .hasMessageContaining("http://");
    }

    @Test
    void createsSettingsRowWhenItIsMissing() {

        when(repository.findById(SiteSettings.SETTINGS_ID))
                .thenReturn(Optional.empty());

        SettingsForm form = new SettingsForm();

        form.setTelegramUrl("https://t.me/remar_support");

        settingsService.saveSettings(form);

        SiteSettings saved = captureSaved();

        assertThat(saved.getId()).isEqualTo(SiteSettings.SETTINGS_ID);
        assertThat(saved.getTelegramUrl())
                .isEqualTo("https://t.me/remar_support");
    }

    @Test
    void returnsFormWithStoredLinks() {

        when(repository.findById(SiteSettings.SETTINGS_ID))
                .thenReturn(Optional.of(existingSettings()));

        SettingsForm form = settingsService.getSettingsForm();

        assertThat(form.getTelegramUrl())
                .isEqualTo("https://t.me/remar_support");

        assertThat(form.getMaxUrl())
                .isEqualTo("https://max.ru/remar");
    }

    @Test
    void returnsEmptyFormWithoutStoredRow() {

        when(repository.findById(SiteSettings.SETTINGS_ID))
                .thenReturn(Optional.empty());

        SettingsForm form = settingsService.getSettingsForm();

        assertThat(form.getTelegramUrl()).isNull();
        assertThat(form.getMaxUrl()).isNull();
    }

    // ==========================================
    // ВСПОМОГАТЕЛЬНЫЕ МЕТОДЫ
    // ==========================================

    private SiteSettings captureSaved() {

        ArgumentCaptor<SiteSettings> captor =
                ArgumentCaptor.forClass(SiteSettings.class);

        verify(repository).save(captor.capture());

        return captor.getValue();
    }

    private static SiteSettings existingSettings() {

        SiteSettings settings = new SiteSettings();

        settings.setId(SiteSettings.SETTINGS_ID);
        settings.setTelegramUrl("https://t.me/remar_support");
        settings.setMaxUrl("https://max.ru/remar");

        return settings;
    }
}
