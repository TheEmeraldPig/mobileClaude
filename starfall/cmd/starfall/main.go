// Starfall desktop entry point. Build for Windows with:
//
//	GOOS=windows go build -ldflags "-H windowsgui" -o Starfall.exe ./cmd/starfall
package main

import (
	"log"
	"os"
	"slices"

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
		log.Fatal(err)
	}
}
