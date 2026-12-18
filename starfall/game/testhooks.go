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
			g.newRun(int(num(arg)))
		case "mix": // mix=ID;ID;ID puts items in the crafting slots, then crafts
			for _, v := range strings.Split(arg, ";") {
				g.addMix(int(num(v)))
			}
			g.craft()
			println("craft:", g.msg)
		case "addmix":
			g.addMix(int(num(arg)))
		case "level":
			g.petMenu = false
			g.loadLevel(int(num(arg)), 0)
			g.st = stPlay
		case "node":
			g.pickNode(int(num(arg)))
		case "ev": // make the first stop this kind and pick it
			g.route[len(g.path)][0] = int(num(arg))
			g.pickNode(0)
		case "act":
			g.force = &Input{interact: true}
		case "knowall":
			for _, r := range recipes {
				g.meta.Known[r.Out.ID] = true
			}
		case "petmenu":
			g.petMenu = true
		case "title":
			g.toTitle()
		case "pet":
			g.meta.Pet = int(num(arg))
		case "cave": // walk into the first hidden cave
			for _, nd := range g.lv.nodes {
				if nd.K == nCave {
					g.pl.X, g.pl.Y = nd.X-.45, nd.Y-2
					g.force = &Input{interact: true}
					break
				}
			}
		case "goto": // goto=X: stand at x
			g.pl.X, g.pl.Y = num(arg), g.lv.ground(num(arg))-2
		case "x":
			g.pl.X = num(arg)
			g.pl.Y = g.lv.ground(num(arg)) - 2
		case "give":
			a, b, _ := strings.Cut(arg, "*")
			g.give(int(num(a)), int(num(b)))
		case "sel":
			g.sel = int(num(arg))
		case "bag":
			g.bag = !g.bag
		case "levelup":
			g.levelUps++
		case "pick":
			g.picking = true
		case "shot":
			g.shotPath = arg
		case "input": // input=moveX;aimX;aimY;use;jump  (aim in world tiles)
			v := strings.Split(arg, ";")
			g.force = &Input{moveX: num(v[0]), ax: num(v[1]), ay: num(v[2]), use: v[3] == "1", jump: v[4] == "1", jumpHeld: v[4] == "1"}
		case "tonode": // stand beside the first node of a kind and keep hitting it
			for _, nd := range g.lv.nodes {
				if nd.K == int(num(arg)) {
					g.pl.X, g.pl.Y = nd.X-2, nd.Y-3
					g.force = &Input{ax: nd.X, ay: nd.Y - .5, use: true}
					break
				}
			}
		case "noinput":
			g.force = nil
		case "state":
			println("state hp", int(g.hp), "x", int(g.pl.X), "y", int(g.pl.Y), "level", g.lv.idx, "ents", len(g.ents), "xp", g.xp, "shards", g.shards, "wood", g.count(itWood), "stone", g.count(itStone), "nodes", len(g.lv.nodes))
			for _, nd := range g.lv.nodes[:min(3, len(g.lv.nodes))] {
				println("node kind", nd.K, "x", int(nd.X*10), "y", int(nd.Y*10))
			}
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
