
package com.digitalstore.repository;

import com.digitalstore.entity.SiteSettings;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Настройки сайта: одна строка с id = 1.
 */
public interface SiteSettingsRepository
        extends JpaRepository<SiteSettings, Integer> {
}
