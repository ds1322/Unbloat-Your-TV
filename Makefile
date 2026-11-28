BREW := $(shell command -v brew >/dev/null && brew --prefix)
export ANDROID_HOME ?= $(BREW)/share/android-commandlinetools
export JAVA_HOME ?= $(BREW)/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
export PATH := $(JAVA_HOME)/bin:$(PATH)

TV ?= $(shell cat .tv-ip 2>/dev/null)
SERIAL = $(TV):5555
APK := app/build/outputs/apk/release/app-release.apk
KEYDIR := $(HOME)/.android

.PHONY: setup connect inventory baseline after debloat restore wrapper keystore build install open make-default print-java print-sdk

print-java:
	@echo $(JAVA_HOME)/bin/java

print-sdk:
	@echo $(ANDROID_HOME)

# Skip Homebrew's dependents check: unrelated broken taps make it fail.
setup: export HOMEBREW_NO_INSTALLED_DEPENDENTS_CHECK=1
setup: export HOMEBREW_NO_AUTO_UPDATE=1
setup:
	brew install openjdk@17 gradle
	brew install --cask android-commandlinetools android-platform-tools
	yes | sdkmanager --sdk_root=$(ANDROID_HOME) --licenses >/dev/null
	sdkmanager --sdk_root=$(ANDROID_HOME) "platforms;android-34" "build-tools;34.0.0"

connect:
	@test -n "$(TV)" || { echo "usage: make connect TV=<tv-ip>"; exit 1; }
	@echo $(TV) > .tv-ip
	adb connect $(TV):5555
	adb devices -l

inventory:
	bash scripts/inventory.sh

baseline:
	bash scripts/measure.sh baseline --reboot

after:
	bash scripts/measure.sh after --reboot

# make debloat BATCH=1   |   make restore [PKG=com.x.y]
debloat:
	bash scripts/debloat.sh $(BATCH)

restore:
	bash scripts/restore.sh $(PKG)

wrapper:
	gradle wrapper --gradle-version 8.9

# One key forever: a different key means uninstalling the launcher to update it.
keystore:
	@if [ -f $(KEYDIR)/tvlauncher.properties ]; then echo "keystore exists"; else \
	  pw=$$(openssl rand -hex 16); mkdir -p $(KEYDIR); \
	  keytool -genkeypair -keystore $(KEYDIR)/tvlauncher.jks -alias tvlauncher -keyalg RSA -keysize 2048 \
	    -validity 10000 -storepass $$pw -keypass $$pw -dname "CN=tvlauncher"; \
	  printf 'storeFile=%s\nstorePassword=%s\nkeyAlias=tvlauncher\nkeyPassword=%s\n' \
	    $(KEYDIR)/tvlauncher.jks $$pw $$pw > $(KEYDIR)/tvlauncher.properties; \
	  chmod 600 $(KEYDIR)/tvlauncher.jks $(KEYDIR)/tvlauncher.properties; fi

build: keystore
	./gradlew assembleRelease
	@ls -lh $(APK) | awk '{print "APK", $$5}'

install: build
	adb -s $(SERIAL) install -r $(APK)

open:
	adb -s $(SERIAL) shell am start -n dev.sks.tvlauncher/.HomeActivity

# Pin Lite Home as HOME, then disable the stock launcher and the setup wizard (whose HOME filter outranks ours).
make-default:
	bash scripts/debloat.sh home
	adb -s $(SERIAL) shell cmd package set-home-activity dev.sks.tvlauncher/.HomeActivity
