<div align="center">

<img src="logo.png" width="140" alt="Screen Cam logo">

# Welcome to Screen Cam

**Your camera, floating on top of any app.**

[![Build APK](../../actions/workflows/build-apk.yml/badge.svg)](../../actions/workflows/build-apk.yml)
![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-2E8BFF)
![Version 2.0](https://img.shields.io/badge/Version-2.0-0B1630)
![Made by Ron](https://img.shields.io/badge/Made%20by-Ron-2E8BFF)

[Features](#features) · [Install](#install) · [Setup](#setup) · [Controls](#controls) · [Help](#help) · [Privacy](#privacy)

</div>

---

## Features

| Area | What you get |
| --- | --- |
| **Camera** | Front and back, up to 4x zoom (depends on your phone), flashlight on the back camera, photo capture |
| **Picture** | 480p, 720p or 1080p, smooth mode, brightness, white balance |
| **Filters** | None, Mono, Noir, Warm, Cool, Vivid |
| **Frames** | Phone, Circle, Square, Rounded |
| **Outline** | 1 to 24 dp thickness. Solid, Dashed, Corners, Double or Glow. One color, gradient or animated RGB |
| **Layout** | Width, height, length, drag, snap to edge, or manual X, Y and Z |
| **Presets** | Save and load 3 of your own looks |

## Install

1. Open the **Actions** tab of this repository.
2. Select **Build APK**, then **Run workflow**.
3. Wait for the green check, then open that run.
4. Download **ScreenCam-APK** and unzip it.
5. Open `ScreenCam.apk` on your phone and allow installing from that source.

> **Coming from version 1.0?** Uninstall it first.

## Setup

1. Open Screen Cam and tap **Camera permission**.
2. Tap **Accessibility service** and turn on **Screen Cam**.
3. Return to the app and tap **Start Camera**.

> **Accessibility switch blocked?** Go to **App info**, tap the three-dot menu, choose **Allow restricted settings**, then try again.

## Controls

| Gesture | Default action |
| --- | --- |
| Drag | Move the camera |
| Pinch | Resize |
| Double tap | Switch front and back |
| Long press | Close the camera |

Double tap and long press can be changed in the **Controls** tab. The notification has **Switch**, **Lock / Unlock** and **Stop** buttons.

## Help

| Problem | Try this |
| --- | --- |
| Camera is black | Close other apps that use the camera, then stop and start again |
| Preview fails | Choose a lower quality in the **Camera** tab |
| Cannot touch the camera | Tap **Lock / Unlock** in the notification |
| Cannot install the update | Uninstall the old app, then install again |

## Privacy

Screen Cam does not read your screen or send anything. It has no internet permission. A photo is saved only when you take one, to `Pictures/ScreenCam` on Android 10 and newer.

## Project files

| File | Purpose |
| --- | --- |
| `MainActivity.java` | App screens and settings |
| `CamService.java` | Floating camera |
| `PhoneView.java` | Frames and outlines |
| `Prefs.java` | Saved settings and presets |
| `.github/workflows/build-apk.yml` | Builds the APK |

---

<div align="center">

**Made by Ron**

</div>
