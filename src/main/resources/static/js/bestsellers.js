/*
 * Карусель блока «Хит продаж».
 *
 * Карточки выводятся сервером. Скрипт листает их порциями:
 * на десктопе — по четыре, на планшете — по две, на телефоне —
 * по одной. Количество видимых карточек задаётся CSS-переменной
 * --bestsellers-visible.
 */
(function () {
    'use strict';

    var reduceMotion = window.matchMedia
            && window.matchMedia(
                    '(prefers-reduced-motion: reduce)'
            ).matches;

    function numberFromCss(value, fallback) {

        var parsed = parseInt(value, 10);

        return isFinite(parsed) && parsed > 0
                ? parsed
                : fallback;
    }

    function initCarousel(root) {

        if (root.getAttribute('data-bestsellers-ready') === 'true') {
            return;
        }

        var track = root.querySelector('[data-bestsellers-track]');

        if (!track) {
            return;
        }

        var cards = Array.prototype.slice.call(
                track.querySelectorAll('.product-card')
        );

        if (!cards.length) {
            return;
        }

        root.setAttribute('data-bestsellers-ready', 'true');

        var prevButton = root.querySelector('[data-bestsellers-prev]');
        var nextButton = root.querySelector('[data-bestsellers-next]');
        var progressThumb = root.querySelector('[data-bestsellers-progress]');
        var progressBar = progressThumb
                ? progressThumb.parentElement
                : null;

        var frame = null;

        function visibleCards() {

            return numberFromCss(
                    window.getComputedStyle(track)
                            .getPropertyValue('--bestsellers-visible'),
                    4
            );
        }

        function pageStep() {

            // Смещаем ровно на первую карточку следующей страницы.
            // Это точнее, чем scrollBy(clientWidth), потому что
            // учитывает gap между карточками.
            var visible = Math.min(visibleCards(), cards.length);
            var nextCard = cards[Math.min(visible, cards.length - 1)];

            if (!nextCard) {
                return track.clientWidth;
            }

            var step = nextCard.offsetLeft - cards[0].offsetLeft;

            return step > 0 ? step : track.clientWidth;
        }

        function maxScroll() {

            return Math.max(
                    0,
                    track.scrollWidth - track.clientWidth
            );
        }

        function updateProgress(scrolled, max) {

            if (!progressThumb || !progressBar) {
                return;
            }

            var widthPercent = Math.max(
                    12,
                    Math.min(
                            100,
                            track.clientWidth / track.scrollWidth * 100
                    )
            );

            var ratio = max > 0
                    ? scrolled / max
                    : 0;

            progressThumb.style.width = widthPercent + '%';

            // translateX в процентах считается от ширины самого
            // ползунка, поэтому переводим оставшийся путь
            // в проценты его собственной ширины.
            progressThumb.style.transform =
                    'translateX('
                    + (ratio * (100 - widthPercent) / widthPercent * 100)
                    + '%)';
        }

        function update() {

            var max = maxScroll();
            var hasOverflow = max > 4;
            var scrolled = Math.min(Math.max(track.scrollLeft, 0), max);

            if (prevButton) {
                prevButton.hidden = !hasOverflow;
                prevButton.disabled = !hasOverflow || scrolled <= 2;
            }

            if (nextButton) {
                nextButton.hidden = !hasOverflow;
                nextButton.disabled = !hasOverflow
                        || scrolled >= max - 2;
            }

            if (progressBar) {
                progressBar.hidden = !hasOverflow;
            }

            if (hasOverflow) {
                updateProgress(scrolled, max);
            }
        }

        function scheduleUpdate() {

            if (frame !== null) {
                return;
            }

            frame = window.requestAnimationFrame(function () {
                frame = null;
                update();
            });
        }

        function move(direction) {

            var behavior = reduceMotion ? 'auto' : 'smooth';

            track.scrollBy({
                left: direction * pageStep(),
                behavior: behavior
            });
        }

        if (prevButton) {
            prevButton.addEventListener('click', function () {
                move(-1);
            });
        }

        if (nextButton) {
            nextButton.addEventListener('click', function () {
                move(1);
            });
        }

        track.addEventListener('scroll', scheduleUpdate, {
            passive: true
        });

        track.addEventListener('keydown', function (event) {

            if (event.key === 'ArrowLeft') {
                event.preventDefault();
                move(-1);
            }

            if (event.key === 'ArrowRight') {
                event.preventDefault();
                move(1);
            }
        });

        if (window.ResizeObserver) {

            new ResizeObserver(scheduleUpdate).observe(track);

        } else {

            window.addEventListener('resize', scheduleUpdate);
        }

        update();
    }

    function init() {

        Array.prototype.forEach.call(
                document.querySelectorAll('.remar-bestsellers'),
                initCarousel
        );
    }

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', init);
    } else {
        init();
    }
})();
