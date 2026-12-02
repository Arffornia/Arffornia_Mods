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
        in
        {
          default = pkgs.mkShell {
            packages = with pkgs; [ jdk21 python3 curl coreutils xvfb-run xorg-server ];
            # GLFW and LWJGL dlopen these; software rendering (llvmpipe) comes from nixpkgs mesa, not the host driver.
            shellHook = ''
              export LD_LIBRARY_PATH="${pkgs.lib.makeLibraryPath glfwLibs}''${LD_LIBRARY_PATH:+:$LD_LIBRARY_PATH}"
              export LIBGL_DRIVERS_PATH="${pkgs.mesa}/lib/dri"
              export __GLX_VENDOR_LIBRARY_NAME=mesa
              export LIBGL_ALWAYS_SOFTWARE=1
              export JAVA_HOME="${pkgs.jdk21}"
            '';
          };
        });
    };
}
