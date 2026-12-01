/*
 * Кнопки мессенджеров на странице оплаченного заказа.
 *
 * Ссылки формирует сервер: в них уже есть текст сообщения
 * с номером заказа, товаром и тарифом. Скрипт нужен только
 * для кнопки «Скопировать сообщение» — на случай, если
 * мессенджер открыл чат без подставленного текста.
 */
(function () {
    'use strict';

    var COPY_LABEL = 'Скопировать сообщение';
    var COPIED_LABEL = 'Сообщение скопировано';
    var ERROR_LABEL = 'Не удалось скопировать, попробуйте ещё раз';
    var RESET_DELAY_MS = 2500;

    function copyText(text) {

        if (navigator.clipboard && window.isSecureContext) {
            return navigator.clipboard.writeText(text);
        }

        return new Promise(function (resolve, reject) {

            var textarea = document.createElement('textarea');

            textarea.value = text;
            textarea.setAttribute('readonly', '');
            textarea.style.position = 'fixed';
            textarea.style.top = '-1000px';

            document.body.appendChild(textarea);
            textarea.select();

            try {

                if (document.execCommand('copy')) {
                    resolve();
                } else {
                    reject(new Error('copy failed'));
                }

            } catch (error) {
                reject(error);
            } finally {
                document.body.removeChild(textarea);
            }
        });
    }

    function resetLabel(button) {

        button.textContent = COPY_LABEL;
        button.removeAttribute('data-copied');
    }

    function setupCopyButton(button) {

        var message = button.getAttribute('data-copy-message');

        if (!message) {
            return;
        }

        button.textContent = COPY_LABEL;

        button.addEventListener('click', function () {

            copyText(message).then(function () {

                button.textContent = COPIED_LABEL;
                button.setAttribute('data-copied', 'true');

            }).catch(function () {

                button.textContent = ERROR_LABEL;

            }).finally(function () {

                window.setTimeout(function () {
                    resetLabel(button);
                }, RESET_DELAY_MS);
            });
        });
    }

    document
            .querySelectorAll('[data-copy-message]')
            .forEach(setupCopyButton);
})();
