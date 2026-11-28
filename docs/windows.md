# Installing from Windows

The installer is a bash script, so on Windows it runs inside **WSL** (Windows Subsystem for Linux).
Building the APK on Windows isn't supported yet, so use the prebuilt APK from the
[Releases page](https://github.com/imsks/Unbloat-Your-TV/releases).

1. **Install WSL.** Open PowerShell as Administrator and run:
   ```powershell
   wsl --install
   ```
   Restart when asked, then open **Ubuntu** from the Start menu and create a username and password.

2. **Install adb and git** in the Ubuntu window:
   ```sh
   sudo apt-get update && sudo apt-get install -y adb git
   ```

3. **Get the repo and the APK:**
   ```sh
   git clone https://github.com/imsks/Unbloat-Your-TV && cd Unbloat-Your-TV
   ```
   Download `lite-home.apk` from the Releases page, then copy it in (your Windows Downloads folder is
   under `/mnt/c/Users/<you>/Downloads`):
   ```sh
   cp /mnt/c/Users/<you>/Downloads/lite-home.apk .
   ```

4. **Run the installer:**
   ```sh
   ./install.sh --apk lite-home.apk
   ```

## If it can't connect to the TV

WSL can usually reach devices on your Wi-Fi. If `adb connect` times out:

- Check the TV's IP again (it can change) and that USB debugging is still on.
- Allow `adb` through Windows Firewall when Windows asks.
- On Windows 11, turn on mirrored networking: create `C:\Users\<you>\.wslconfig` with
  ```ini
  [wsl2]
  networkingMode=mirrored
  ```
  then run `wsl --shutdown` in PowerShell and open Ubuntu again.
