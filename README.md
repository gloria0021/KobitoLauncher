# KobitoLauncher

English | [日本語](README.ja.md)

KobitoLauncher is a home screen app inspired by Pixel Launcher, designed for elegance with Material 3 Expressive and rich use of translucency. It also supports notification dots, gestures, a calendar, a feed, hidden apps and backup.

<table align="left">
<tr>
<td>

https://github.com/user-attachments/assets/fbd3969a-c5bd-4ace-9df3-52eaf9515fdb

</td>
</tr>
</table>

<table align="left">
<tr>
<td>

## Install

### Google Play

<a href="https://play.google.com/store/apps/details?id=jp.miyavi.android.kobitolauncher"><img src="docs/store/play-card.png" width="440" alt="KobitoLauncher | Modern Design (Google Play)"></a>

### GitHub

[Download the latest release](https://github.com/gloria0021/KobitoLauncher/releases/latest)

</td>
</tr>
</table>

<br clear="all">

## Requirements

- Android 13 or later

## Features

### Translucency

Choose from two kinds of translucency: Glass and Blur. It applies to widgets too, and folders have an elegant look as well.

<p>
  <img src="docs/media/home.jpg" width="220" alt="Home screen with weather and clock widgets, folders and the dock">
  <img src="docs/media/home-theme-warm.jpg" width="220" alt="The same home screen with a different wallpaper and theme color">
  <img src="docs/media/folder-open.jpg" width="220" alt="An open folder">
  <img src="docs/media/settings-translucency.jpg" width="220" alt="Translucency settings with a live preview">
</p>

### Slide to open from a folder
Long-press a folder and, without lifting your finger, slide to choose an app.

https://github.com/user-attachments/assets/9d43f3fe-e24c-4bf4-964a-eaba4a35d67d



### Widget stacks

Stack widgets of the same size by dropping one onto another. Swipe up or down to switch between them. Long-press and choose Edit stack to spread them out as cards, where you can reorder them, remove one, or move one back to the home screen.

<p>
  <img src="docs/media/widget-stack.jpg" width="220" alt="Scrolling through a widget stack, with its widgets shown as cards">
  <img src="docs/media/widget-stack-edit.jpg" width="220" alt="Editing a widget stack, with buttons to remove a widget or move it to the home screen">
</p>

### Calendar

Swipe right from the home screen to see today's events as a timeline or a day view. You can set up multiple views, such as personal, work and family.

<p>
  <img src="docs/media/calendar.jpg" width="220" alt="Calendar timeline with today's events and free time">
  <img src="docs/media/calendar-day.jpg" width="220" alt="Calendar day view with events as blocks on the hours">
</p>

### Feed

Show your RSS feeds, and save articles too. On devices that support ML Kit, articles in other languages can also be translated into your own automatically, using on-device translation.

| Feed | On-device translation |
| --- | --- |
| https://github.com/user-attachments/assets/31f2e182-20fc-4fe2-875c-0f94394eef45 | https://github.com/user-attachments/assets/a7794c14-852b-4e73-acd9-d4d3a56bb8a3 |

### Custom app settings

Edit each app's label, icon, swipe-up shortcut and visibility.

<p>
  <img src="docs/media/app-settings.jpg" width="220" alt="App settings with the app's icon and name, Swipe up to open, Show in All apps and App info">
  <img src="docs/media/app-settings-swipe.jpg" width="220" alt="Choosing the app that opens when you swipe up on an icon">
</p>

### Bubbles and split screen

Long-press an app and tap Bubble to open it in a small floating window. It stays on top of the screen while you use other apps.

Tap Split screen to choose another app for the other half (some apps don’t support it). Both work from Home and from All apps.

<p>
  <img src="docs/media/app-menu.jpg" width="220" alt="App long-press menu with shortcuts, bubble and app settings">
  <img src="docs/media/bubble.jpg" width="220" alt="A maps app open in a small window, with bubbles lined up above it">
</p>

## Permissions

Only the features you use need permissions. The app never reads notification content.

| Permission | Used for |
| --- | --- |
| Notification access | Notification dots |
| Accessibility | Gestures |
| Notifications | Bubbles |
| Calendar (read only) | Calendar |
| Internet | Feed (only after you choose to use it on the first-run screens or in settings) |

## License

KobitoLauncher is released under the [MIT License](LICENSE). Icons are [Hugeicons](https://hugeicons.com/) (MIT). The licenses of the bundled libraries are listed in the app (Settings → Open source licenses).

## Privacy

KobitoLauncher doesn't collect anything. It connects to the internet only for the feed, and only if you choose to use it. See the [privacy policy](docs/privacy-policy.md).
