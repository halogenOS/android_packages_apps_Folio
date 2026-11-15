# SPDX-FileCopyrightText: The halogenOS Project
# SPDX-License-Identifier: Apache-2.0
{
  inputs = {
    nixpkgs.url = "github:NixOS/nixpkgs/nixos-unstable";
    rust-overlay = {
      url = "github:oxalica/rust-overlay";
      inputs.nixpkgs.follows = "nixpkgs";
    };
    lucide = {
      url = "github:lucide-icons/lucide/53fab88ff9d1b48f4704b5b5b560d6b4d560bf4c";
      flake = false;
    };
  };

  outputs =
    {
      self,
      nixpkgs,
      rust-overlay,
      lucide,
      ...
    }:
    let
      inherit (nixpkgs) lib;
      versions = (lib.importTOML ./gradle/libs.versions.toml).versions;
      crate = ./dsp/native;
      rustVersion = (lib.importTOML (crate + "/Cargo.toml")).package.rust-version;
      forEachSystem =
        build:
        lib.genAttrs [ "x86_64-linux" "aarch64-linux" "aarch64-darwin" ] (
          system:
          build {
            pkgs = import nixpkgs {
              inherit system;
              overlays = [ rust-overlay.overlays.default ];
            };
            androidenv =
              (import nixpkgs {
                inherit system;
                config = {
                  allowUnfree = true;
                  android_sdk.accept_license = true;
                };
              }).androidenv;
          }
        );
      rustFor =
        pkgs:
        pkgs.rust-bin.stable.${rustVersion}.default.override {
          targets = [
            "aarch64-linux-android"
            "x86_64-linux-android"
          ];
        };
      androidSdkFor =
        androidenv:
        (androidenv.composeAndroidPackages {
          platformVersions = [ "${versions.compile-sdk}.0" ];
          buildToolsVersions = [ versions.build-tools ];
          includeNDK = true;
          ndkVersions = [ versions.ndk ];
          includeCmake = false;
        }).androidsdk;
    in
    {
      devShells = forEachSystem (
        { pkgs, androidenv }:
        {
          default = pkgs.mkShell {
            packages = [
              pkgs.gradle_9
              pkgs.jdk21
              pkgs.ffmpeg-headless
              (rustFor pkgs)
            ];
            JAVA_HOME = pkgs.jdk21.home;
            ANDROID_HOME = "${androidSdkFor androidenv}/libexec/android-sdk";
            LUCIDE_ICONS = lucide;
          };
        }
      );

      checks = forEachSystem (
        { pkgs, ... }:
        let
          kotlinTool =
            name: sources:
            pkgs.runCommand name
              {
                nativeBuildInputs = [
                  pkgs.kotlin
                  pkgs.jdk21_headless
                ];
              }
              ''
                export HOME=$TMPDIR
                mkdir -p $out
                kotlinc ${sources} -include-runtime -d $out/${name}.jar
              '';
          wireCodes =
            pkgs.runCommand "wire-codes" { nativeBuildInputs = [ pkgs.jdk21_headless ]; } ''
              java -jar ${
                kotlinTool "wire-codes" ./build-logic/src/main/kotlin/org/halogenos/apps/folio/build/codes
              }/wire-codes.jar rust $out ${crate}/codes/*.properties
            '';
          crateCheck =
            name: command:
            pkgs.runCommand name { nativeBuildInputs = [ (rustFor pkgs) ]; } ''
              export CARGO_HOME=$TMPDIR/cargo
              export OUT_DIR=${wireCodes}
              cd ${crate}
              ${command} --offline --locked --target-dir $TMPDIR/target
              touch $out
            '';
        in
        {
          clippy = crateCheck "clippy" "cargo clippy --all-targets";
          tests = crateCheck "tests" "cargo test";
          format = pkgs.runCommand "format" { nativeBuildInputs = [ (rustFor pkgs) ]; } ''
            cd ${crate}
            cargo fmt --check
            touch $out
          '';
          rules = pkgs.runCommand "rules" { nativeBuildInputs = [ pkgs.jdk21_headless ]; } ''
            java -jar ${
              kotlinTool "rules" ./build-logic/src/main/kotlin/org/halogenos/apps/folio/build/rules
            }/rules.jar ${self}
            touch $out
          '';
        }
      );
    };
}
