# KobitoLauncher

English | [日本語](README.ja.md)

KobitoLauncher is a home screen app inspired by Pixel Launcher, designed for elegance with Material 3 Expressive and rich use of translucency. It also supports notification dots, gestures, a calendar, a feed, hidden apps and backup.

https://github.com/user-attachments/assets/fbd3969a-c5bd-4ace-9df3-52eaf9515fdb

## Requirements

- Android 13 or later

## Features

### Translucency

Choose from two kinds of translucency: Glass and Blur. It applies to widgets too, and folders have an elegant look as well.

<p>
  <img src="docs/media/settings-translucency.jpg" width="220" alt="Translucency settings with a live preview">
  <img src="docs/media/widgets.jpg" width="220" alt="Home screen page with a clock, weather and news widgets">
  <img src="docs/media/folder-open.jpg" width="220" alt="An open folder">
</p>

### Slide to open from a folder

Long-press a small folder to fan out the apps inside. Keep your finger on the folder, move it slightly like on a touchpad to pick one, and lift to open it.

### Widget stacks

Stack widgets of the same size by dropping one onto another. Swipe up or down to switch between them. Long-press and choose Edit stack to spread them out as cards, where you can reorder them, remove one, or move one back to the home screen.

<p>
  <img src="docs/media/widget-stack.jpg" width="220" alt="Scrolling through a widget stack, with its widgets shown as cards">
  <img src="docs/media/widget-stack-edit.jpg" width="220" alt="Editing a widget stack, with buttons to remove a widget or move it to the home screen">
</p>

### Calendar

Swipe right from the home screen to see your day as a timeline or a day view. Swipe up or down to switch between views, each with its own calendars. It reads the calendars already on your device and never changes them.

### Feed

Show your RSS feeds, and save articles too. On devices that support ML Kit, articles in other languages can also be translated into your own automatically, using on-device translation.

https://github.com/user-attachments/assets/31f2e182-20fc-4fe2-875c-0f94394eef45

### Custom app settings

Edit each app's label, icon, swipe-up shortcut and visibility.

<p>
  <img src="docs/media/app-settings.jpg" width="220" alt="App settings with the app's icon and name, Swipe up to open, Show in All apps and App info">
  <img src="docs/media/app-settings-swipe.jpg" width="220" alt="Choosing the app that opens when you swipe up on an icon">
</p>

### Bubbles

Long-press an app and tap Bubble to open it in a small floating window. It stays on top of the screen while you use other apps.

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
| Internet | Feed (only after you allow the connection in settings) |

## License

KobitoLauncher is released under the [MIT License](LICENSE). Icons are [Hugeicons](https://hugeicons.com/) (MIT). The licenses of the bundled libraries are listed in the app (Settings → Open source licenses).

## Privacy

KobitoLauncher doesn't collect anything. It connects to the internet only for the feed, and only if you allow it. See the [privacy policy](docs/privacy-policy.md).
