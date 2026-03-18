# LaserPurrrsue Android App Frontend 
# How to Run

This guide explains how to install everything and run the app in Android Studio.

---

# 1. What You Need to Install

# Install Android Studio
Download and install:
https://developer.android.com/studio

During installation:
- Keep default settings
- Make sure Android SDK is installed

# Install Android Emulator (if not already)

In Android Studio:
- Go to **Tools and Device Manager**
- Click **Create Device**
- Choose any phone (Pixel recommended)
- Download a system image (API 33+ or latest)

# 2. Open the Project

1. Open **Android Studio**
2. Click **Open**
3. Select the folder
4. Click **Open**

# 3. Wait for Gradle Sync

After opening:

- Android Studio will start **Gradle Sync**
- This downloads dependencies and prepares the app

You will see messages like:
Syncing Gradle...
Downloading...
Indexing...

Wait until it finishes.

# 4. Run the App (Emulator)

1. At the top, select your emulator device
2. Click the green **Run ▶ button**

Android Studio will:
- Build the app
- Install it on the emulator
- Open it automatically

# 5. How to Use the App

1. Open the app
2. Click **Sign Up** (first time)
3. Login
4. Enter:
   - RTSP URL
   - WebSocket URL
5. Go to Home
6. Click **Open Control**

# 6. Common Issues

# Run button not working
- Make sure you opened correct foulder
- Wait for Gradle sync to finish

# WebSocket not connecting
- Check backend is running
- Make sure phone and backend are on same Wi-Fi

# Done 

You should now be able to:
- Open the project
- Build the app
- Run it on emulator or phone