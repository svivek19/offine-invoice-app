#!/bin/bash
set -e

echo "=== Setting up Android SDK Environment ==="

# Define directories
SDK_DIR="/home/vivek/Android/Sdk"
CMDLINE_ZIP="cmdline-tools.zip"
JAVA_HOME_PATH="/home/vivek/.antigravity/extensions/redhat.java-1.12.0-linux-x64/jre/17.0.4.1-linux-x86_64"

# Set Java environment variables
export JAVA_HOME="$JAVA_HOME_PATH"
export PATH="$JAVA_HOME/bin:$PATH"

echo "Using Java version:"
java -version

# Check if SDK directory already exists and contains platforms
if [ -d "$SDK_DIR/platforms/android-34" ]; then
    echo "Android SDK for API 34 is already set up. Skipping download."
    exit 0
fi

# Create target directories
mkdir -p "$SDK_DIR"
mkdir -p "$SDK_DIR/cmdline-tools"

# Download Android SDK command line tools
echo "Downloading command-line tools..."
curl -sSLo "$CMDLINE_ZIP" "https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip"

echo "Extracting command-line tools..."
unzip -q "$CMDLINE_ZIP" -d "$SDK_DIR/cmdline-tools"
rm "$CMDLINE_ZIP"

# Rename extracted folder to 'latest' as required by Android SDK structure
rm -rf "$SDK_DIR/cmdline-tools/latest"
mv "$SDK_DIR/cmdline-tools/cmdline-tools" "$SDK_DIR/cmdline-tools/latest"

echo "Installing platforms and build tools..."
# Accept all licenses
yes | "$SDK_DIR/cmdline-tools/latest/bin/sdkmanager" --licenses > /dev/null

# Install android-34, build-tools-34.0.0, and platform-tools
"$SDK_DIR/cmdline-tools/latest/bin/sdkmanager" "platforms;android-34" "build-tools;34.0.0" "platform-tools"

echo "Android SDK setup complete!"
