<p align="center">
  <img src="docs/media/banner.png" alt="Cover Studio" width="100%">
</p>

<p align="center">
  <a href="https://github.com/German-Wejt-Update/CoverStudio/releases/latest"><img src="https://img.shields.io/github/v/release/German-Wejt-Update/CoverStudio?label=%D1%81%D0%BA%D0%B0%D1%87%D0%B0%D1%82%D1%8C%20APK&style=for-the-badge&color=7c4dff" alt="Скачать APK"></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-3ddc84?style=for-the-badge&logo=android&logoColor=white" alt="Android 8.0+">
  <img src="https://img.shields.io/badge/license-MIT-blue?style=for-the-badge" alt="MIT">
</p>

<p align="center">
  <b>Русский</b> · <a href="#english">English</a>
</p>

---

**Cover Studio** — бесплатное Android-приложение для обложек Steam Deck. Делаете обложку, Hero, лого или анимированное лого на телефоне или планшете, одной кнопкой отправляете на SteamGridDB — и ставите на портативке через плагин SteamGridDB в Decky Loader.

Подходит для Steam Deck и других портативок на SteamOS или Bazzite. Приложение **не собирает никаких данных**: ключ SteamGridDB и ключи ИИ хранятся только на вашем устройстве.

<p align="center">
  <a href="https://github.com/German-Wejt-Update/CoverStudio/releases/latest"><b>⬇ Скачать последнюю версию</b></a>
</p>

## Как это выглядит

<table>
  <tr>
    <td width="50%"><img src="docs/media/demo_frames.gif" alt="Рамки платформ"></td>
    <td width="50%"><img src="docs/media/demo_sgdb.gif" alt="Рамки с SteamGridDB"></td>
  </tr>
  <tr>
    <td align="center">Рамки платформ листаются страницами</td>
    <td align="center">Галерея SteamGridDB прямо в приложении</td>
  </tr>
  <tr>
    <td colspan="2"><img src="docs/media/demo_logo.gif" alt="Анимации лого"></td>
  </tr>
  <tr>
    <td colspan="2" align="center">Анимации лого: эффект перекрашивается в ваш цвет и поворачивается вместе с лого</td>
  </tr>
</table>

## Возможности

| | |
|---|---|
| 🖼 **Все форматы SteamGridDB** | Grid вертикальный и горизонтальный, Hero, лого, иконка |
| 🔎 **Поиск игр** | С опечатками, сокращениями и по-русски; игры не из Steam — эмуляторы и ярлыки |
| 📦 **Рамки платформ** | Как у настоящих коробок: PlayStation, Nintendo, Sega, Xbox, ПК, Steam, постеры; свои рамки и шаблоны |
| ✂️ **Умная подгонка фото** | Без растяжения: размытые края, обрезка по фокусу, однотонный фон; удаление фона у лого |
| 🔤 **Текстовые лого** | Металл, неон, 8-бит, золото и другие стили; свои шрифты из Google Fonts, DaFont или файла |
| ✨ **Анимации** | 14 эффектов лого, эффекты текста по буквам, фон и частицы; сохранение в анимированный APNG |
| 🤖 **ИИ** | Генерация картинок и чат прямо в приложении |
| ☁️ **Загрузка на SteamGridDB** | Одной кнопкой: игра, раздел, стиль и теги подставляются сами |
| 🌍 **16 языков** | Русский, английский, немецкий, французский, испанский, японский, китайский, корейский и другие |

<details>
<summary><b>Все рамки платформ</b></summary>
<br>
<img src="docs/media/platform_frames.png" alt="Рамки платформ">
</details>

<details>
<summary><b>Все анимации лого</b></summary>
<br>
<img src="docs/media/logo_animations.gif" alt="Анимации лого">
</details>

## Установка

1. Откройте **[последний релиз](https://github.com/German-Wejt-Update/CoverStudio/releases/latest)** и скачайте `CoverStudio_<версия>.apk`.
2. Откройте файл на телефоне или планшете и разрешите установку из этого источника.

**Обновление:** установите новый APK поверх старого — все проекты сохранятся. Потом удалите старый APK-файл из загрузок.

## Как поставить обложку на Steam Deck

1. **В Cover Studio:** сделайте обложку → **Экспорт → Проекты → SteamGridDB → «Загрузить на SteamGridDB»**.
2. **На портативке:** выделите игру → **Start** (или ⚙ на странице игры) → **Change Artwork…** → выберите свою обложку.

Без интернета: скопируйте файлы из `Downloads/SteamGrid` на портативку и выберите их в плагине как локальные файлы.

<details>
<summary><b>Сборка из исходников</b></summary>
<br>

Нужны JDK 17+, `android.jar` (Android SDK, platform 34), D8/R8, apktool 3.0.x, uber-apk-signer 1.3.0 и свой ключ подписи. Пути задаются переменными окружения — подробности в начале [`build.sh`](build.sh).

```bash
./build.sh   # → build/CoverStudio_<версия>.apk
```
</details>

## Лицензия

[MIT](LICENSE). Названия и логотипы платформ принадлежат их владельцам. Steam и Steam Deck — товарные знаки Valve Corporation. Приложение не связано с Valve и SteamGridDB.

---

<a id="english"></a>

## English

**Cover Studio** is a free Android app for Steam Deck artwork. Make a cover, hero, logo or animated logo on your phone or tablet, upload it to SteamGridDB in one tap, and apply it on your handheld with the SteamGridDB plugin for Decky Loader.

Works for Steam Deck and other SteamOS or Bazzite handhelds. The app **collects no data**: your SteamGridDB key and AI keys stay on your device.

### Features
- **Every SteamGridDB format** — portrait and landscape Grid, Hero, Logo, Icon.
- **Game search** that forgives typos and abbreviations; non-Steam games (emulators, shortcuts) too.
- **Platform frames** that look like real game boxes: PlayStation, Nintendo, Sega, Xbox, PC, Steam, posters; your own frames and templates.
- **Smart photo fitting** without stretching: blurred edges, focus crop, solid background; logo background removal.
- **Text logos** in metal, neon, 8-bit, gold and more; your own fonts from Google Fonts, DaFont or a file.
- **Animations** — 14 logo effects, per-letter text effects, backgrounds and particles; saved as animated APNG.
- **AI** image generation and chat built in.
- **One-tap SteamGridDB upload** with game, category, style and tags filled in.
- **16 languages.**

### Install
1. Open the **[latest release](https://github.com/German-Wejt-Update/CoverStudio/releases/latest)** and download `CoverStudio_<version>.apk`.
2. Open it on your phone or tablet and allow installs from this source.

**Updating:** install the new APK over the old one — your projects are kept. Then delete the old APK file from Downloads.

### Applying artwork on Steam Deck
1. **In Cover Studio:** make the artwork → **Export → Projects → SteamGridDB → "Upload to SteamGridDB"**.
2. **On the handheld:** select the game → **Start** (or ⚙ on the game page) → **Change Artwork…** → pick yours.

Offline: copy the files from `Downloads/SteamGrid` to the handheld and choose them in the plugin as local files.

### Building
Requires JDK 17+, `android.jar` (Android SDK platform 34), D8/R8, apktool 3.0.x, uber-apk-signer 1.3.0 and your own signing key. See the top of [`build.sh`](build.sh).

### License
[MIT](LICENSE). Platform names and logos belong to their owners. Steam and Steam Deck are trademarks of Valve Corporation. Not affiliated with Valve or SteamGridDB.
