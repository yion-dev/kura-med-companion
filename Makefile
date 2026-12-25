.PHONY: help build release-phone bundle run launch emu logs devices clean test ml-test

ANDROID_RUN := ./android/run.sh

help:
	@echo "Kura (MedAssist) CLI commands:"
	@echo "  make build          Build universal Android debug APK (works on emulator & phone)"
	@echo "  make release-phone  Build shrunken R8 arm64-v8a/armeabi-v7a release APKs for phones"
	@echo "  make bundle         Build release Android App Bundle (.aab) for Play Store / bundletool"
	@echo "  make run            Build, start emulator (if no phone connected), install & launch"
	@echo "  make launch         Install & launch existing APK without rebuilding"
	@echo "  make emu            Start Android emulator (override with AVD=name)"
	@echo "  make logs           Stream Android app logs (logcat)"
	@echo "  make devices        List connected phones and available AVDs"
	@echo "  make clean          Clean Android Gradle build outputs"
	@echo "  make test           Run both Python ML unit tests and Android JVM unit tests"
	@echo "  make ml-test        Run Python ML pipeline unit tests only"

build:
	@$(ANDROID_RUN) build

release-phone:
	@./android/gradlew -p ./android assembleRelease -PsplitAbis=true
	@ls -lh android/app/build/outputs/apk/release/*.apk

bundle:
	@./android/gradlew -p ./android bundleRelease
	@ls -lh android/app/build/outputs/bundle/release/*.aab

run:
	@$(ANDROID_RUN) run

launch:
	@$(ANDROID_RUN) launch

emu:
	@$(ANDROID_RUN) emu $(AVD)

logs:
	@$(ANDROID_RUN) logs

devices:
	@$(ANDROID_RUN) devices

clean:
	@$(ANDROID_RUN) clean

ml-test:
	@./ml/.venv/bin/python -m unittest discover -s ml/tests -v

test: ml-test
	@./android/gradlew -p ./android testDebugUnitTest
