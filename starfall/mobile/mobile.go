// Package mobile is the Android entry point, bound into an .aar with ebitenmobile.
package mobile

import (
	"github.com/TheEmeraldPig/mobileClaude/starfall/game"
	"github.com/hajimehoshi/ebiten/v2"
	"github.com/hajimehoshi/ebiten/v2/mobile"
)

// The game is made on the first frame, after the app has set the data folder.
type lazy struct{ g *game.Game }

func (l *lazy) Update() error {
	if l.g == nil {
		l.g = game.NewGame()
	}
	return l.g.Update()
}

func (l *lazy) Draw(s *ebiten.Image) {
	if l.g != nil {
		l.g.Draw(s)
	}
}

func (l *lazy) Layout(w, h int) (int, int) {
	if l.g == nil {
		return w, h
	}
	return l.g.Layout(w, h)
}

var game0 = &lazy{}

func init() { mobile.SetGame(game0) }

// SetDataDir tells the game where to keep its save.
func SetDataDir(dir string) { game.DataDir = dir }

// Save is called when the app goes to the background.
func Save() {
	if game0.g != nil {
		game0.g.Save()
	}
}
