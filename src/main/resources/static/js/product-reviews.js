/*
 * Отзывы на карточке товара.
 *
 * Все отзывы приходят с сервера. Скрипт только показывает
 * первые четыре и открывает следующие порциями по четыре.
 * Без JavaScript скрытые отзывы показывает <noscript>-стиль
 * в шаблоне товара.
 */
(function () {
    'use strict';

    var VISIBLE_REVIEWS = 4;
    var VISIBLE_STEP = 4;

    function setupShowMore(section, items) {

        var button = section.querySelector('[data-reviews-more]');

        if (!button) {
            return;
        }

        var visible = Math.min(VISIBLE_REVIEWS, items.length);

        function applyVisibility() {

            items.forEach(function (item, index) {
                item.hidden = index >= visible;
            });

            if (visible >= items.length) {

                button.hidden = true;
                return;
            }

            button.hidden = false;
            button.textContent = 'Показать ещё '
                    + Math.min(
                            VISIBLE_STEP,
                            items.length - visible
                    );
        }

        button.addEventListener('click', function () {

            visible = Math.min(
                    visible + VISIBLE_STEP,
                    items.length
            );

            applyVisibility();
        });

        applyVisibility();
    }

    function initSection(section) {

        if (section.getAttribute('data-reviews-ready') === 'true') {
            return;
        }

        section.setAttribute('data-reviews-ready', 'true');

        var list = section.querySelector('[data-review-list]');

        if (!list) {
            return;
        }

        var items = Array.prototype.slice.call(
                list.querySelectorAll('[data-review-item]')
        );

        if (!items.length) {
            return;
        }

        setupShowMore(section, items);
    }

    function init() {

        Array.prototype.forEach.call(
                document.querySelectorAll('[data-review-section]'),
                initSection
        );
    }

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', init);
    } else {
        init();
    }
})();
