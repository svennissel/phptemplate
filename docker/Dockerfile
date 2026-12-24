# Entspricht dem Produktivserver: PHP 8.5 mit Apache.
FROM php:8.5-apache

RUN apt-get update \
 && apt-get install -y --no-install-recommends \
      git unzip rsync shellcheck \
      libicu-dev libpng-dev libjpeg62-turbo-dev libwebp-dev libavif-dev \
 && docker-php-ext-configure gd --with-jpeg --with-webp --with-avif \
 && docker-php-ext-install -j"$(nproc)" pdo_mysql intl gd \
 && pecl install pcov \
 && docker-php-ext-enable pcov \
 && rm -rf /var/lib/apt/lists/* /tmp/pear

RUN a2enmod ssl

COPY --from=composer:2 /usr/bin/composer /usr/local/bin/composer
COPY apache.conf /etc/apache2/sites-available/000-default.conf
COPY php.ini /usr/local/etc/php/conf.d/zz-einkauf.ini

# Der Webserver läuft unter der Benutzer-ID des Entwicklers (siehe docker-compose.yml),
# deshalb müssen die Verzeichnisse für beliebige Benutzer beschreibbar sein.
RUN mkdir -p /srv/app/public /srv/installer/public /srv/abdeckung \
 && chmod -R 0777 /srv

ENV COMPOSER_HOME=/tmp/composer
WORKDIR /srv/app
