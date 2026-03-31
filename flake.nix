{
  description = "bb-vtt - Babashka utilities for WebVTT transcript workflows";

  inputs = {
    nixpkgs.url = "github:NixOS/nixpkgs/nixos-unstable";
    flake-utils.url = "github:numtide/flake-utils";
  };

  outputs = {
    self,
    nixpkgs,
    flake-utils,
  }:
    flake-utils.lib.eachDefaultSystem (
      system: let
        pkgs = nixpkgs.legacyPackages.${system};

        babashka = pkgs.babashka;

        bb-vtt = pkgs.stdenv.mkDerivation {
          pname = "bb-vtt";
          version = "0.1.0";

          src = ./.;

          nativeBuildInputs = [pkgs.makeWrapper];
          buildInputs = [babashka];

          installPhase = ''
            mkdir -p $out/bin $out/share/bb-vtt

            cp -r src $out/share/bb-vtt/
            cp bb.edn $out/share/bb-vtt/

            makeWrapper ${babashka}/bin/bb $out/bin/bb-vtt \
              --prefix PATH : ${babashka}/bin \
              --add-flags "-cp $out/share/bb-vtt/src" \
              --add-flags "--config $out/share/bb-vtt/bb.edn"
          '';

          meta = with pkgs.lib; {
            description = "Babashka utilities for WebVTT transcript workflows";
            homepage = "https://github.com/anomalyco/bb-vtt";
            license = licenses.mit;
            maintainers = [];
            platforms = platforms.unix;
          };
        };
      in {
        formatter = pkgs.alejandra;
        packages = {
          default = bb-vtt;
        };

        devShells.default = pkgs.mkShell {
          buildInputs = with pkgs; [
            babashka
            clojure
            clj-kondo
            cljfmt
          ];

          shellHook = ''
            echo "bb-vtt Dev Environment"
            echo "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"
            echo "Babashka version: $(bb --version)"
            echo ""
            echo "Quick start:"
            echo "  bb convert -i <file.json>  - Convert JSON to VTT"
            echo "  bb shift -i <file.vtt> --by <seconds>  - Shift timestamps"
            echo "  bb test                      - Run tests"
            echo ""
            echo "  nix build       - Build the package"
            echo "  nix run         - Run the built package"
            export SHELL=''${OLDSHELL:-$SHELL}
          '';
        };

        apps = {
          default = {
            type = "app";
            program = "${bb-vtt}/bin/bb-vtt";
            meta = {
              description = "Run bb-vtt CLI";
            };
          };
        };
      }
    );
}
