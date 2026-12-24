{
  description = "Arffornia_Mods dev shell: JDK 21, and the X11/GL libraries `make scene` needs under xvfb";

  inputs.nixpkgs.url = "github:NixOS/nixpkgs/nixos-26.05";

  outputs = { self, nixpkgs }:
    let
      systems = [ "x86_64-linux" "aarch64-linux" ];
      forAll = f: nixpkgs.lib.genAttrs systems (system: f nixpkgs.legacyPackages.${system});
    in
    {
      devShells = forAll (pkgs:
        let
          glfwLibs = with pkgs; [
            libGL
            libglvnd
            mesa
            openal
            libx11
            libxext
            libxcursor
            libxrandr
            libxi
            libxxf86vm
            libxrender
            libxfixes
            libxcb
            libxau
            libxdmcp
          ];
          # WebGUI's Chromium (libcef.so, jcef_helper) for the progression viewer in `make playthrough`.
          cefLibs = with pkgs; [
            glib
            nss
            nspr
            dbus
            atk
            at-spi2-atk
            at-spi2-core
            cups
            libxcomposite
            libxdamage
            libgbm
            expat
            libxkbcommon
            pango
            cairo
            systemdMinimal
            alsa-lib
            stdenv.cc.cc.lib
          ];
        in
        {
          default = pkgs.mkShell {
            packages = with pkgs; [ jdk21 (python3.withPackages (ps: [ ps.numpy ps.pillow ])) imagemagick nodejs curl coreutils xvfb-run xorg-server xdotool ];
            # GLFW and LWJGL dlopen these; software rendering (llvmpipe) comes from nixpkgs mesa, not the host driver.
            shellHook = ''
              export LD_LIBRARY_PATH="${pkgs.lib.makeLibraryPath (glfwLibs ++ cefLibs)}:${pkgs.jdk21}/lib/openjdk/lib''${LD_LIBRARY_PATH:+:$LD_LIBRARY_PATH}"
              export LIBGL_DRIVERS_PATH="${pkgs.mesa}/lib/dri"
              export __GLX_VENDOR_LIBRARY_NAME=mesa
              export LIBGL_ALWAYS_SOFTWARE=1
              export JAVA_HOME="${pkgs.jdk21}"
            '';
          };
        });
    };
}
