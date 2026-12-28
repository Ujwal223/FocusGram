#!/bin/sh
set -e

cat << "EOF"
=======================================================
          FocusGram Release Build Utility
=======================================================
EOF

CHOICE="$1"

if [ -z "$CHOICE" ]; then
    echo "Select target package variant to build:"
    echo "  1) Standard FocusGram (com.ujwal.focusgram)"
    echo "  2) F-Droid FocusGram (com.ujwal.focusgram, without Originals icons)"
    echo "  3) Uncloned Instagram (com.instagram.android - replaces official app)"
    echo "  4) All Variants (Standard, F-Droid, and Uncloned)"
    printf "Enter choice [1-4] (default 1): "
    read -r USER_INPUT
    CHOICE="${USER_INPUT:-1}"
fi

case "$CHOICE" in
    1|--standard|-s)
        echo ""
        echo "--> Building Standard FocusGram (com.ujwal.focusgram)..."
        ./gradlew :app:assembleStandardRelease -PuseInstaPackage=false
        ;;
    2|--fdroid|-f)
        echo ""
        echo "--> Building F-Droid FocusGram (com.ujwal.focusgram)..."
        ./gradlew :app:assembleFdroidRelease -PuseInstaPackage=false
        ;;
    3|--insta|-i)
        echo ""
        echo "--> Building Uncloned Instagram Package Edition (com.instagram.android)..."
        ./gradlew :app:assembleStandardRelease -PuseInstaPackage=true
        ;;
    4|--both|--all|-b|-a)
        echo ""
        echo "--> [1/3] Building Standard FocusGram (com.ujwal.focusgram)..."
        ./gradlew :app:assembleStandardRelease -PuseInstaPackage=false

        echo ""
        echo "--> [2/3] Building F-Droid FocusGram (com.ujwal.focusgram)..."
        ./gradlew :app:assembleFdroidRelease -PuseInstaPackage=false

        echo ""
        echo "--> [3/3] Building Uncloned Instagram Package Edition (com.instagram.android)..."
        ./gradlew :app:assembleStandardRelease -PuseInstaPackage=true
        ;;
    *)
        echo "Invalid selection: $CHOICE. Please choose 1, 2, 3, or 4."
        exit 1
        ;;
esac

echo ""
echo "======================================================="
echo "Build finished! Generated APK outputs:"
echo "======================================================="
ls -lh app/build/outputs/apk/*/release/*.apk 2>/dev/null || true
echo ""
