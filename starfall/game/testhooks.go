package game

import (
	"image"
	"image/png"
	"os"
	"strconv"
	"strings"

	"github.com/hajimehoshi/ebiten/v2"
)

// STARFALL_SCRIPT runs commands at given frames for automated checks, e.g.
// "10:start,30:x=60,90:shot=/tmp/a.png,100:quit". Commands: start, level=N, x=TILE,
// give=ITEM*N, sel=N, bag, levelup, use=X;Y (aim and hold, world tiles), shot=PATH, quit.
func (g *Game) runScript() {
	for len(g.script) > 0 {
		f := strings.SplitN(g.script[0], ":", 2)
		if n, _ := strconv.Atoi(f[0]); g.frame < n || len(f) < 2 {
			return
		}
		g.script = g.script[1:]
		cmd, arg, _ := strings.Cut(f[1], "=")
		num := func(s string) float64 { v, _ := strconv.ParseFloat(s, 64); return v }
		switch cmd {
		case "start":
			g.newRun()
		case "level":
			g.loadLevel(int(num(arg)))
		case "x":
			g.pl.X = num(arg)
			g.pl.Y = float64(g.lv.surf[int(num(arg))]) - 2
		case "give":
			a, b, _ := strings.Cut(arg, "*")
			g.give(int(num(a)), int(num(b)))
		case "sel":
			g.sel = int(num(arg))
		case "bag":
			g.bag = !g.bag
		case "levelup":
			g.levelUps++
		case "shop":
			g.st = stShop
		case "shot":
			g.shotPath = arg
		case "input": // input=moveX;aimX;aimY;use;jump  (aim in world tiles)
			v := strings.Split(arg, ";")
			g.force = &Input{moveX: num(v[0]), ax: num(v[1]), ay: num(v[2]), use: v[3] == "1", jump: v[4] == "1", jumpHeld: v[4] == "1"}
		case "noinput":
			g.force = nil
		case "state":
			println("state hp", int(g.hp), "x", int(g.pl.X), "y", int(g.pl.Y), "level", g.lv.idx, "ents", len(g.ents), "xp", g.xp, "shards", g.shards, "wood", g.count(itWood), "dirt", g.count(itDirt), "stone", g.count(itStone))
		case "pin":
			g.meta.Pin = int(num(arg))
		case "play":
			g.play()
		case "fps":
			println("fps", int(ebiten.ActualFPS()), "tps", int(ebiten.ActualTPS()))
		case "quit":
			if OnQuit != nil {
				OnQuit()
			}
			os.Exit(0)
		}
	}
}

// OnQuit runs before a scripted quit (used for profiling).
var OnQuit func()

func (g *Game) saveShot(dst *ebiten.Image) {
	if g.shotPath == "" {
		return
	}
	b := dst.Bounds()
	img := image.NewRGBA(b)
	dst.ReadPixels(img.Pix)
	if f, err := os.Create(g.shotPath); err == nil {
		png.Encode(f, img)
		f.Close()
	}
	g.shotPath = ""
}

// WindowSize reads STARFALL_SIZE=WxH.
func WindowSize() (int, int) {
	w, h, ok := strings.Cut(os.Getenv("STARFALL_SIZE"), "x")
	if !ok {
		return 1280, 720
	}
	a, _ := strconv.Atoi(w)
	b, _ := strconv.Atoi(h)
	return a, b
}
