// Glowdelve: a run-based delving game in a destructible, lit pixel world.
// Desktop entry point (Windows, Linux, macOS). Build with:
//
//	go build -ldflags "-H windowsgui -X github.com/TheEmeraldPig/mobileClaude/glowdelve/game.Version=42" -o Glowdelve.exe ./cmd/glowdelve
//
// Add -tags steam for Steam builds (Steam handles updates, so the built-in updater is off).
package main

import (
	"log"

	"github.com/TheEmeraldPig/mobileClaude/glowdelve/game"
	"github.com/hajimehoshi/ebiten/v2"
)

func main() {
	g := game.NewGame()
	ebiten.SetWindowTitle("Glowdelve")
	ebiten.SetWindowSize(1280, 720)
	if w, h := game.WindowSizeOverride(); w > 0 {
		ebiten.SetWindowSize(w, h)
	}
	ebiten.SetWindowResizingMode(ebiten.WindowResizingModeEnabled)
	ebiten.SetFullscreen(game.StartFullscreen())
	ebiten.SetWindowIcon(game.WindowIcons())
	if err := ebiten.RunGame(g); err != nil {
		log.Fatal(err)
	}
}
