// Starfall desktop entry point. Build for Windows with:
//
//	GOOS=windows go build -ldflags "-H windowsgui" -o Starfall.exe ./cmd/starfall
package main

import (
	"log"
	"os"
	"os/exec"
	"slices"
	"strings"

	"github.com/TheEmeraldPig/mobileClaude/starfall/game"
	"github.com/hajimehoshi/ebiten/v2"
)

func main() {
	game.SkipLauncher = slices.Contains(os.Args[1:], "--play")
	g := game.NewGame()
	ebiten.SetWindowTitle("Starfall")
	ebiten.SetWindowSize(game.WindowSize())
	ebiten.SetWindowResizingMode(ebiten.WindowResizingModeEnabled)
	defer g.Save()
	if err := ebiten.RunGame(g); err != nil {
		if os.Getenv("STARFALL_NOAUDIO") == "" && strings.Contains(err.Error(), "oto") {
			// no working sound device: start again without sound
			g.Save()
			exe, _ := os.Executable()
			cmd := exec.Command(exe, os.Args[1:]...)
			cmd.Env = append(os.Environ(), "STARFALL_NOAUDIO=1")
			if cmd.Start() == nil {
				return
			}
		}
		log.Fatal(err)
	}
}
