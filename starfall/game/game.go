// Package game is Starfall: a run-based action platformer. Fight through generated open-sky
// levels, mine and craft gear, beat each biome's boss, and unlock new classes and pets as you play.
package game

import (
	_ "embed"
	"encoding/json"
	"fmt"
	"image/color"
	"math"
	"math/rand"
	"os"
	"path/filepath"
	"slices"
	"strconv"
	"strings"

	"github.com/hajimehoshi/ebiten/v2"
	"github.com/hajimehoshi/ebiten/v2/inpututil"
)

//go:embed assets/PixelifySans.ttf
var pixelFont []byte // Pixelify Sans, SIL Open Font License (assets/PixelifySans-OFL.txt)

var DataDir string // save folder; empty means the user config folder

const (
	stTitle = iota
	stPlay
	stOver
	stLaunch
	stMap
)

type Meta struct {
	Runs, Best, Wins               int
	Pin                            int          // launcher: build to play, 0 = newest
	NoAutoUpdate, Fullscreen, Mute bool         // launcher settings
	Known                          map[int]bool // recipes discovered, by item made
	Kills, Mined, Cooked           int          // for unlocking classes and pets
	Punched, Salves, Bombs         int
	Caves, Bosses                  int
	Pet                            int // pet taken along, 0 = none
	Class, Start                   int // last picks on the new-run screen
}

// Stats raised by one point per level.
var stats = []struct{ Name, Desc string }{
	{"Strength", "+12% damage"},
	{"Vitality", "+20 max health"},
	{"Agility", "+8% speed, +20% gathering"},
	{"Wisdom", "+20 mana, faster healing"},
}

type Input struct {
	moveX, ax, ay       float64
	jump, jumpHeld, use bool
	interact            bool
	taps, rtaps         [][2]float64 // UI presses (left and right button) this frame, in screen pixels
}

type Game struct {
	W, H, st, frame int
	touch           bool
	meta            Meta
	time, ts        float64
	in              Input
	sticks          map[ebiten.TouchID]int // 1 joystick, 2 jump, 3 aim
	stickO, stickP  [2]float64
	stickUp         bool
	shotPath        string
	force           *Input // scripted input for tests

	// run
	seed                        int
	lv                          *Level
	pl                          Body
	hp, maxHP, mana, maxMana    float64
	regen, dmgMul, spdMul       float64
	mineMul                     float64
	xp, xpNext, plv, levelUps   int
	jumps, maxJumps, armor, sel int
	shards                      int
	inv                         [16]Stack
	ents                        []Ent
	shots                       []Shot
	drops                       []Drop
	parts                       []Part
	camX, camY, shake           float64
	squash, inv0, useCd, swing  float64
	swingLen, swingDir, face    float64
	walkT                       float64
	heads                       [16]*ebiten.Image
	bookPage                    int
	before, unlocks             []string // what was unlocked when the run began, and what this run unlocked
	cls, startItem              int
	nextLevel, bag, paused      bool
	banner                      string
	bannerT, endT, deadT        float64
	won                         bool
	stat                        [4]int
	mix                         [3]int // ingredients in the crafting slots
	food                        float64
	picking                     bool
	msg                         string
	swapSel                     int
	route                       [][]int // kinds of place in each column of the map
	path                        []int   // the place chosen in each column so far
	event                       int     // shop, rest or shrine being visited, or -1
	stock                       []Stack
	price                       []int
	outside                     *saved // the level left behind while in a cave
	petX, petY, petCd, hunger   float64
	stepT                       float64
	petMenu                     bool
	amb                         []Part // drifting pollen, spores, embers and leaves
	wall, mouth                 *ebiten.Image
	hills, trees, clouds        [3]*ebiten.Image
	rocks                       [2]*ebiten.Image
	ores                        [nItems]*ebiten.Image
	gnd                         []*ebiten.Image // the ground, baked in strips
	gTop                        float64         // world y of the ground strips' top
	sky, pix, ui, lit           *ebiten.Image
	uiK                         float64 // screen pixels per UI pixel
	script                      []string
	la                          launcher
}

func NewGame() *Game {
	initSound()
	g := &Game{sticks: map[ebiten.TouchID]int{}, swapSel: -1}
	g.touch = os.Getenv("STARFALL_TOUCH") == "1"
	if b, err := os.ReadFile(savePath()); err == nil {
		json.Unmarshal(b, &g.meta)
	}
	if g.meta.Known == nil {
		g.meta.Known = map[int]bool{}
	}
	for _, id := range basicRecipes {
		g.meta.Known[id] = true
	}
	if s := os.Getenv("STARFALL_SCRIPT"); s != "" {
		g.script = strings.Split(s, ",")
	}
	g.seed = rand.Intn(1 << 30)
	g.lv = genLevel(g.seed, 0) // title screen backdrop
	g.buildSprites()
	g.camX, g.camY = 10, 24
	if useLauncher() {
		g.startLauncher()
	} else if !g.touch {
		ebiten.SetFullscreen(g.meta.Fullscreen)
	}
	return g
}

func savePath() string {
	dir := DataDir
	if dir == "" {
		d, err := os.UserConfigDir()
		if err != nil {
			d = "."
		}
		dir = filepath.Join(d, "Starfall")
	}
	os.MkdirAll(dir, 0o755)
	return filepath.Join(dir, "starfall.json")
}

func (g *Game) Save() {
	b, _ := json.Marshal(g.meta)
	os.WriteFile(savePath(), b, 0o644)
}

func (g *Game) newRun(class int) {
	g.seed = rand.Intn(1 << 30)
	g.maxHP = 100
	g.hp, g.maxMana, g.mana = g.maxHP, 40, 40
	g.dmgMul, g.spdMul, g.mineMul, g.regen = 1, 1, 1, .4
	g.xp, g.plv, g.xpNext, g.levelUps = 0, 1, 18, 0
	g.maxJumps, g.armor, g.sel, g.shards, g.hunger = 1, 0, 0, 0, 1
	g.before = g.unlockedNames()
	if g.meta.Pet > 0 && !pets[g.meta.Pet-1].ok(&g.meta) {
		g.meta.Pet = 0
	}
	g.inv, g.stat, g.mix, g.food, g.msg = [16]Stack{}, [4]int{}, [3]int{}, 100, ""
	g.cls = class
	if s := g.startOpts()[min(g.meta.Start, len(g.startOpts())-1)]; s.ID != 0 { // you start with nothing but this
		g.give(s.ID, s.N)
	}
	switch classes[class].Name {
	case "Knight":
		g.maxHP += 40
	case "Ranger":
		g.spdMul, g.maxJumps = 1.15, g.maxJumps+1
	case "Mystic":
		g.maxHP -= 20
		g.maxMana += 40
	case "Miner":
		g.mineMul = 2
	case "Hunter":
		g.dmgMul += .25
	case "Cook":
		g.hunger = .5
	case "Explorer":
		g.spdMul = 1.08
	case "Survivor":
		g.maxHP += 20
		g.regen *= 2
	case "Starborn":
		g.maxHP += 30
		g.maxMana += 30
	}
	g.hp, g.mana = g.maxHP, g.maxMana
	g.won, g.endT, g.deadT = false, 0, 0
	g.makeRoute()
	g.st = stMap
}

// loadLevel makes the fight at column i of the map; v picks which of its places.
func (g *Game) loadLevel(i, v int) {
	g.lv = genLevel(g.seed+v*7919, i)
	g.ents, g.shots, g.drops, g.parts, g.outside = nil, nil, nil, nil, nil
	g.pl = Body{X: 5.6, Y: g.lv.ground(6) - 2.1, W: .9, H: 2}
	g.petX, g.petY = 4, g.lv.ground(4)
	g.buildSprites()
	g.populate()
	g.banner, g.bannerT = fmt.Sprintf("%s  %d-%d", biomeNames[g.lv.biome], g.lv.biome+1, i%3+1), 3
	if g.lv.boss {
		g.banner = biomeNames[g.lv.biome] + "  Boss: " + kinds[7+g.lv.biome].Name
	}
	g.camX, g.camY = -1e9, 0
}

func (g *Game) endRun() {
	g.meta.Runs++
	g.meta.Best = max(g.meta.Best, g.lv.idx+1)
	if g.won {
		g.meta.Wins++
	}
	g.Save()
	g.unlocks = nil
	for _, n := range g.unlockedNames() {
		if !slices.Contains(g.before, n) {
			g.unlocks = append(g.unlocks, n)
		}
	}
	g.st = stOver
}

// Input
func (g *Game) readInput() {
	in := &g.in
	*in = Input{ax: in.ax, ay: in.ay, taps: in.taps, rtaps: in.rtaps}
	if g.force != nil {
		*in = *g.force
		return
	}
	W, H := float64(g.W), float64(g.H)
	if !g.touch {
		mx, my := ebiten.CursorPosition()
		if inpututil.IsMouseButtonJustPressed(ebiten.MouseButtonLeft) {
			in.taps = append(in.taps, [2]float64{float64(mx), float64(my)})
		}
		if inpututil.IsMouseButtonJustPressed(ebiten.MouseButtonRight) {
			in.rtaps = append(in.rtaps, [2]float64{float64(mx), float64(my)})
		}
		key := func(ks ...ebiten.Key) bool {
			for _, k := range ks {
				if ebiten.IsKeyPressed(k) {
					return true
				}
			}
			return false
		}
		if key(ebiten.KeyA, ebiten.KeyArrowLeft) {
			in.moveX--
		}
		if key(ebiten.KeyD, ebiten.KeyArrowRight) {
			in.moveX++
		}
		in.jumpHeld = key(ebiten.KeyW, ebiten.KeySpace, ebiten.KeyArrowUp)
		for _, k := range []ebiten.Key{ebiten.KeyW, ebiten.KeySpace, ebiten.KeyArrowUp} {
			in.jump = in.jump || inpututil.IsKeyJustPressed(k)
		}
		in.use = ebiten.IsMouseButtonPressed(ebiten.MouseButtonLeft) && !g.overUI(float64(mx), float64(my))
		in.ax, in.ay = g.camX+float64(mx)/g.ts, g.camY+float64(my)/g.ts
		for i := 0; i < 8; i++ {
			if inpututil.IsKeyJustPressed(ebiten.Key1 + ebiten.Key(i)) {
				g.sel = i
			}
		}
		if _, dy := ebiten.Wheel(); dy != 0 {
			g.sel = (g.sel + 8 - int(math.Copysign(1, dy))) % 8
		}
		in.interact = inpututil.IsKeyJustPressed(ebiten.KeyF) || inpututil.IsKeyJustPressed(ebiten.KeyEnter)
		if inpututil.IsKeyJustPressed(ebiten.KeyE) || inpututil.IsKeyJustPressed(ebiten.KeyTab) {
			g.bag = !g.bag
		}
		if inpututil.IsKeyJustPressed(ebiten.KeyEscape) {
			if g.bag {
				g.bag = false
			} else {
				g.paused = !g.paused
			}
		}
		if inpututil.IsKeyJustPressed(ebiten.KeyQ) {
			if !g.bag {
				g.throwOut(g.sel, 1)
			} else if g.swapSel >= 0 {
				g.throwOut(g.swapSel, 99)
				g.swapSel = -1
			}
		}
		if inpututil.IsKeyJustPressed(ebiten.KeyM) {
			g.meta.Mute = !g.meta.Mute
			g.Save()
		}
		if inpututil.IsKeyJustPressed(ebiten.KeyF11) {
			ebiten.SetFullscreen(!ebiten.IsFullscreen())
		}
		return
	}
	for _, id := range inpututil.AppendJustPressedTouchIDs(nil) {
		x, y := ebiten.TouchPosition(id)
		fx, fy := float64(x), float64(y)
		switch {
		case g.st != stPlay || g.bag || g.paused || g.levelUps > 0 || g.overUI(fx, fy):
			in.taps = append(in.taps, [2]float64{fx, fy})
		case fx < W*.33 && fy > H*.3:
			g.sticks[id] = 1
			g.stickO, g.stickP = [2]float64{fx, fy}, [2]float64{fx, fy}
		case math.Hypot(fx-g.jumpBtn()[0], fy-g.jumpBtn()[1]) < g.jumpBtn()[2]*1.3:
			g.sticks[id] = 2
			in.jump = true
		default:
			g.sticks[id] = 3
		}
	}
	for id, role := range g.sticks {
		if inpututil.IsTouchJustReleased(id) {
			delete(g.sticks, id)
			continue
		}
		x, y := ebiten.TouchPosition(id)
		fx, fy := float64(x), float64(y)
		switch role {
		case 1:
			g.stickP = [2]float64{fx, fy}
			dx, dy := fx-g.stickO[0], fy-g.stickO[1]
			r := H * .09
			if math.Abs(dx) > r*.25 {
				in.moveX = math.Max(-1, math.Min(1, dx/r))
			}
			if dy < -r*.7 {
				in.jumpHeld = true
				in.jump = !g.stickUp
				g.stickUp = true
			} else {
				g.stickUp = false
			}
		case 2:
			in.jumpHeld = true
		case 3:
			in.use = true
			in.ax, in.ay = g.camX+fx/g.ts, g.camY+fy/g.ts
		}
	}
}

func (g *Game) jumpBtn() [3]float64 {
	return [3]float64{float64(g.W) - g.u()*48, float64(g.H) - g.u()*62, g.u() * 24}
}

func (g *Game) u() float64 { return math.Min(float64(g.W), float64(g.H)*1.6) / 600 }

func (g *Game) tapped(x, y, w, h float64) bool { return hit(&g.in.taps, x, y, w, h) }

func (g *Game) rtapped(x, y, w, h float64) bool { return hit(&g.in.rtaps, x, y, w, h) }

func hit(taps *[][2]float64, x, y, w, h float64) bool {
	for _, t := range *taps {
		if t[0] >= x && t[0] < x+w && t[1] >= y && t[1] < y+h {
			*taps = nil
			return true
		}
	}
	return false
}

// Screen areas the HUD uses, so world clicks there don't mine or attack.
func (g *Game) overUI(x, y float64) bool {
	u := g.u()
	hx, hy, hs := g.hotbar()
	if y > hy-u*4 && x > hx-u*4 && x < hx+hs*8+u*4 {
		return true
	}
	return y < u*40 && x > float64(g.W)-u*120
}

func (g *Game) hotbar() (x, y, s float64) {
	u := g.u()
	s = u * 40
	return float64(g.W)/2 - s*4, float64(g.H) - s - u*8, s
}

// Update
func (g *Game) Update() error {
	if g.ts == 0 {
		return nil
	}
	g.frame++
	g.runScript()
	g.readInput()
	g.music()
	dt := 1.0 / 60
	g.time += dt
	switch g.st {
	case stTitle, stLaunch:
		if g.st == stLaunch {
			g.updateLauncher()
		}
		g.camX += dt * 3
		if g.camX > float64(g.lv.W)-60 {
			g.camX = 10
		}
	case stPlay:
		if !g.bag && g.mix != [3]int{} {
			g.clearMix()
		}
		if g.bag || g.paused || g.levelUps > 0 || g.endT > 0 && g.endT < .1 {
			break
		}
		if g.deadT > 0 || g.endT > 0 {
			dt *= .35
		}
		g.updatePlayer(dt)
		g.updatePet(dt)
		g.updateAmbient(dt)
		g.interact()
		g.updateEnts(dt)
		g.updateShots(dt)
		g.updateDrops(dt)
		for i := 0; i < len(g.parts); i++ {
			p := &g.parts[i]
			p.Life += dt
			p.VY += p.Grav * dt
			p.X += p.VX * dt
			p.Y += p.VY * dt
			if p.Life > p.Max {
				g.parts = append(g.parts[:i], g.parts[i+1:]...)
				i--
			}
		}
		g.squash = math.Max(0, g.squash-dt)
		g.shake = math.Max(0, g.shake-dt)
		g.bannerT -= dt
		if g.nextLevel {
			g.nextLevel = false
			g.sound("portal")
			switch g.lv.kind {
			case lkCave:
				g.leaveCave()
			default:
				g.st = stMap
			}
		}
		if g.hp <= 0 {
			if g.deadT == 0 {
				g.sound("die")
			}
			g.deadT += dt / .35
			if g.deadT > 1.5 {
				g.endRun()
			}
		}
		if g.endT > 0 {
			if g.endT -= dt / .35; g.endT <= .1 {
				g.won = true
				g.endRun()
			}
		}
	}
	// camera
	vw, vh := float64(g.W)/g.ts, float64(g.H)/g.ts
	if g.st == stPlay || g.st == stOver {
		tx, ty := g.pl.X+g.pl.W/2-vw/2, g.pl.Y-vh*.55
		if g.camX < -1e8 {
			g.camX, g.camY = tx, ty
		}
		g.camX += (tx - g.camX) * .12
		g.camY += (ty - g.camY) * .12
	}
	g.camX = math.Max(0, math.Min(float64(g.lv.W)-vw, g.camX))
	return nil
}

func (g *Game) Layout(w, h int) (int, int) {
	s := ebiten.Monitor().DeviceScaleFactor()
	g.W, g.H = int(float64(w)*s), int(float64(h)*s)
	g.ts = artPx * math.Max(1, math.Round(float64(g.H)/270)) // whole art pixels, so they stay square
	return g.W, g.H
}

// Drawing helpers for buttons

var (
	panelCol = color.RGBA{14, 16, 34, 215}
	edgeCol  = rgb(0x8fb8ff)
	gold     = rgb(0xffd870)
)

// box draws a w by h panel in the middle of the screen and returns its corner.
func (g *Game) box(w, h float64) (float64, float64) {
	x, y := (float64(g.W)-w)/2, (float64(g.H)-h)/2
	g.panel(g.ui, x, y, w, h)
	return x, y
}

func (g *Game) panel(dst *ebiten.Image, x, y, w, h float64) {
	u := g.u()
	rrect(dst, x-u*1.5, y-u*1.5, w+u*3, h+u*3, u*12, alpha(edgeCol, .5))
	rrect(dst, x, y, w, h, u*11, panelCol)
}

func (g *Game) button(dst *ebiten.Image, label string, x, y, w, h float64, on bool) bool {
	c := rgb(0x3a4a8a)
	if !on {
		c = rgb(0x2a2e44)
	}
	rrect(dst, x, y+h*.08, w, h, h*.3, shade(c, .6))
	rrect(dst, x, y, w, h, h*.3, c)
	rrect(dst, x+h*.1, y+h*.06, w-h*.2, h*.35, h*.2, alpha(rgb(0xffffff), .12))
	tc := color.Color(color.White)
	if !on {
		tc = rgb(0x8890a8)
	}
	g.text(dst, label, x+w/2, y+h/2, h*.42, tc, 1)
	if on && g.tapped(x, y, w, h) {
		g.sound("click")
		return true
	}
	return false
}

func (g *Game) Draw(dst *ebiten.Image) {
	W, H := float64(g.W), float64(g.H)
	cam := [2]float64{g.camX, g.camY}
	if g.shake > 0 {
		g.camX += (rand.Float64() - .5) * g.shake * 1.2
		g.camY += (rand.Float64() - .5) * g.shake * 1.2
	}
	// the world is drawn as pixel art into a small buffer, then scaled up crisply
	k := g.ts / artPx
	pw, ph := int(W/k)+2, int(H/k)+2
	if g.pix == nil || g.pix.Bounds().Dx() != pw || g.pix.Bounds().Dy() != ph {
		g.pix = ebiten.NewImage(pw, ph)
	}
	g.pix.Clear()
	g.camX, g.camY = math.Floor(g.camX*artPx)/artPx, math.Floor(g.camY*artPx)/artPx
	sw, sh, ts := g.W, g.H, g.ts
	g.W, g.H, g.ts, pixelArt = pw, ph, artPx, true
	g.drawWorld(g.pix)
	g.W, g.H, g.ts, pixelArt = sw, sh, ts, false
	op := &ebiten.DrawImageOptions{}
	op.GeoM.Scale(k, k)
	dst.DrawImage(g.pix, op)
	// the HUD and menus are pixel art too, a little finer than the world
	g.uiK = math.Max(1, math.Round(H/360))
	uw, uh := int(W/g.uiK)+1, int(H/g.uiK)+1
	if g.ui == nil || g.ui.Bounds().Dx() != uw || g.ui.Bounds().Dy() != uh {
		g.ui = ebiten.NewImage(uw, uh)
	}
	g.ui.Clear()
	for _, p := range g.parts {
		if p.Text != "" {
			g.text(g.ui, p.Text, g.sx(p.X)/g.uiK, g.sy(p.Y)/g.uiK, ts*.55/g.uiK, alpha(p.Col, math.Min(1, 2*(1-p.Life/p.Max))), 1)
		}
	}
	g.camX, g.camY = cam[0], cam[1]
	// clicks wait here until a frame draws the buttons they hit, however update and draw rates differ
	for _, t := range []*[][2]float64{&g.in.taps, &g.in.rtaps} {
		for i := range *t {
			(*t)[i][0] /= g.uiK
			(*t)[i][1] /= g.uiK
		}
	}
	g.W, g.H, pixelArt = uw, uh, true
	g.drawUI(g.ui)
	g.in.taps, g.in.rtaps = nil, nil
	g.W, g.H, pixelArt = sw, sh, false
	op = &ebiten.DrawImageOptions{}
	op.GeoM.Scale(g.uiK, g.uiK)
	dst.DrawImage(g.ui, op)
	g.saveShot(dst)
}

func (g *Game) drawUI(dst *ebiten.Image) {
	W, H, u := float64(g.W), float64(g.H), g.u()
	switch g.st {
	case stTitle:
		rrect(dst, -10, -10, W+20, H+20, 0, alpha(color.RGBA{8, 10, 30, 255}, .35))
		if g.picking || g.petMenu {
			if g.picking {
				g.drawClassPick(dst)
			} else {
				g.drawPetMenu(dst)
			}
			break
		}
		g.text(dst, "STARFALL", W/2, H*.2, u*64, rgb(0xfff2c0), 1)
		g.text(dst, "a frontier roguelite", W/2, H*.2+u*44, u*18, rgb(0xc8d8ff), 1)
		bw, bh := u*180, u*38
		for i, b := range []string{"Play", "Pets"} {
			if g.button(dst, b, W/2-bw/2, H*.48+float64(i)*u*48, bw, bh, true) {
				g.picking, g.petMenu = i == 0, i == 1
			}
		}
		n := 0
		for _, c := range classes {
			n += b2i(c.unlocked(&g.meta))
		}
		g.text(dst, fmt.Sprintf("Runs %d    Best %d/9    Wins %d    Classes %d/%d", g.meta.Runs, g.meta.Best, g.meta.Wins, n, len(classes)), W/2, H*.9, u*16, gold, 1)
		if !g.touch {
			g.text(dst, "A/D move   W/Space jump   Mouse use item   1-8 select   E bag & crafting   F interact", W/2, H*.96, u*12, rgb(0xb0c0e0), 1)
		}
	case stLaunch:
		g.drawLauncher(dst)
	case stPlay:
		g.drawHUD(dst)
	case stMap:
		g.drawMap(dst)
	case stOver:
		_, py := g.box(u*340, u*210)
		title := "Run over"
		if g.won {
			title = "The star is yours!"
		}
		g.text(dst, title, W/2, py+u*32, u*28, color.White, 1)
		g.text(dst, fmt.Sprintf("Reached %s %d-%d   Level %d", biomeNames[g.lv.biome], g.lv.biome+1, g.lv.idx%3+1, g.plv), W/2, py+u*70, u*14, rgb(0xc8d8ff), 1)
		if len(g.unlocks) > 0 {
			g.textWrap(dst, "Unlocked: "+strings.Join(g.unlocks, ", "), W/2, py+u*100, u*14, u*320, gold)
		}
		if g.button(dst, "Continue", W/2-u*90, py+u*140, u*180, u*44, true) {
			g.toTitle()
		}
	}
}

func (g *Game) drawHUD(dst *ebiten.Image) {
	W, H, u := float64(g.W), float64(g.H), g.u()
	bar := func(y, w, v, m float64, c color.RGBA, label string) {
		rrect(dst, u*12, y, w, u*14, u*7, color.RGBA{10, 12, 26, 190})
		rrect(dst, u*12, y, math.Max(u*14, w*v/m), u*14, u*7, c)
		rrect(dst, u*16, y+u*2, math.Max(u*6, w*v/m-u*8), u*4, u*2, alpha(rgb(0xffffff), .3))
		g.text(dst, label, u*18+w, y+u*7, u*12, color.White, 0)
	}
	if _, p := g.nearby(); p != "" {
		g.text(dst, p, W/2, H-u*74, u*14, color.White, 1)
	}
	if g.bannerT > 0 {
		g.text(dst, g.banner, W/2, H*.32, u*26, alpha(rgb(0xffffff), math.Min(1, g.bannerT)), 1)
	}
	bar(u*12, u*180, math.Max(0, g.hp), g.maxHP, rgb(0xff5a6a), fmt.Sprintf("%d/%d", int(math.Max(0, g.hp)), int(g.maxHP)))
	bar(u*30, u*120, g.mana, g.maxMana, rgb(0x5aa8ff), "")
	foodCol := rgb(0xe8a040)
	if g.food < 20 && int(g.time*3)%2 == 0 {
		foodCol = rgb(0xff4040)
	}
	bar(u*48, u*120, g.food, 100, foodCol, "Food")
	rrect(dst, u*12, u*66, u*120, u*5, u*2.5, color.RGBA{10, 12, 26, 190})
	rrect(dst, u*12, u*66, u*120*float64(g.xp)/float64(g.xpNext), u*5, u*2.5, gold)
	g.text(dst, fmt.Sprintf("Lv %d", g.plv), u*140, u*69, u*12, gold, 0)
	g.text(dst, strconv.Itoa(g.shards), W-u*130, u*22, u*16, gold, 2)
	g.drawIcon(dst, -1, W-u*142-float64(len(strconv.Itoa(g.shards)))*u*9, u*22, u*20, 0)
	if g.button(dst, "Bag", W-u*120, u*8, u*52, u*30, true) {
		g.bag = !g.bag
	}
	if g.button(dst, "II", W-u*62, u*8, u*50, u*30, true) {
		g.paused = !g.paused
	}
	// hotbar
	hx, hy, hs := g.hotbar()
	for i := 0; i < 8; i++ {
		x := hx + float64(i)*hs
		c := color.RGBA{12, 14, 30, 190}
		rrect(dst, x+u*2, hy, hs-u*4, hs, u*9, c)
		if i == g.sel {
			rrect(dst, x+u*1, hy-u*1, hs-u*2, hs+u*2, u*10, alpha(gold, .9))
			rrect(dst, x+u*3.5, hy+u*2.5, hs-u*7, hs-u*5, u*7, c)
		}
		if s := g.inv[i]; s.ID != 0 {
			g.drawIcon(dst, s.ID, x+hs/2, hy+hs/2, hs*.62, 0)
			if s.N > 1 {
				g.text(dst, strconv.Itoa(s.N), x+hs-u*7, hy+hs-u*9, u*11, color.White, 2)
			}
		}
		if g.tapped(x, hy, hs, hs) {
			g.sel = i
		}
	}
	if g.armor != 0 {
		g.drawIcon(dst, g.armor, u*24, u*90, u*22, 0)
	}
	// boss health
	for _, e := range g.ents {
		if kd := kinds[e.K]; kd.AI >= aiBoar {
			m := kd.HP * (1 + .12*float64(g.lv.idx))
			bw := W * .4
			rrect(dst, W/2-bw/2, u*62, bw, u*12, u*6, color.RGBA{10, 12, 26, 200})
			rrect(dst, W/2-bw/2, u*62, bw*math.Max(0, e.HP)/m, u*12, u*6, kd.Col)
			g.text(dst, kd.Name, W/2, u*54, u*14, color.White, 1)
		}
	}
	if g.lv.portal && !g.lv.boss && g.pl.X < g.lv.exitX-30 {
		g.text(dst, "Reach the portal >", W-u*12, u*58, u*12, rgb(0xb0c8ff), 2)
	}
	if g.touch { // joystick and jump button
		o, sp := [2]float64{g.stickO[0] / g.uiK, g.stickO[1] / g.uiK}, [2]float64{g.stickP[0] / g.uiK, g.stickP[1] / g.uiK}
		if _, ok := g.findRole(1); !ok {
			o = [2]float64{u * 90, H - u*80}
			sp = o
		}
		rrect(dst, o[0]-H*.09, o[1]-H*.09, H*.18, H*.18, 6, alpha(rgb(0xffffff), 30.0/255))
		rrect(dst, sp[0]-H*.04, sp[1]-H*.04, H*.08, H*.08, 6, alpha(rgb(0xffffff), 70.0/255))
		j := g.jumpBtn()
		rrect(dst, j[0]-j[2], j[1]-j[2], j[2]*2, j[2]*2, 6, alpha(rgb(0xffffff), 40.0/255))
		g.text(dst, "Jump", j[0], j[1], u*12, alpha(rgb(0xffffff), 200.0/255), 1)
	}
	switch {
	case g.levelUps > 0:
		g.drawLevelUp(dst)
	case g.bag:
		g.drawBag(dst)
	case g.paused:
		_, py := g.box(u*240, u*198)
		g.text(dst, "Paused", W/2, py+u*26, u*24, color.White, 1)
		if g.button(dst, "Resume", W/2-u*90, py+u*50, u*180, u*40, true) {
			g.paused = false
		}
		if g.button(dst, "Give up run", W/2-u*90, py+u*98, u*180, u*40, true) {
			g.paused = false
			g.endRun()
		}
		if g.button(dst, "Sound: "+map[bool]string{false: "On", true: "Off"}[g.meta.Mute]+" (M)", W/2-u*90, py+u*146, u*180, u*40, true) {
			g.meta.Mute = !g.meta.Mute
			g.Save()
		}
	}
}

func (g *Game) findRole(r int) (ebiten.TouchID, bool) {
	for id, v := range g.sticks {
		if v == r {
			return id, true
		}
	}
	return 0, false
}

func (g *Game) drawLevelUp(dst *ebiten.Image) {
	W, u := float64(g.W), g.u()
	_, py := g.box(u*380, u*250)
	g.text(dst, fmt.Sprintf("Level %d! Raise a stat", g.plv), W/2, py+u*26, u*22, gold, 1)
	for i, st := range stats {
		y := py + u*52 + float64(i)*u*48
		if g.button(dst, fmt.Sprintf("%s %d", st.Name, g.stat[i]), W/2-u*170, y, u*160, u*40, true) {
			g.stat[i]++
			g.levelUps--
			switch i {
			case 0:
				g.dmgMul += .12
			case 1:
				g.maxHP += 20
				g.hp += 20
			case 2:
				g.spdMul += .08
				g.mineMul += .2
			case 3:
				g.maxMana += 20
				g.regen += .6
			}
		}
		g.text(dst, st.Desc, W/2, y+u*20, u*12, rgb(0xa8b8d8), 0)
	}
}

func (g *Game) drawBag(dst *ebiten.Image) {
	W, H, u := float64(g.W), float64(g.H), g.u()
	px, py, pw, ph := W/2-u*290, H*.06, u*580, H*.78-u*20
	g.panel(dst, px, py, pw, ph)
	s := u * 44
	slot := func(x, y, s float64, c color.RGBA, id, n int) {
		rrect(dst, x+u*2, y+u*2, s-u*4, s-u*4, u*8, c)
		if id != 0 {
			g.drawIcon(dst, id, x+s/2, y+s/2, s*.6, 0)
		}
		if n > 1 {
			g.text(dst, strconv.Itoa(n), x+s-u*7, y+s-u*9, u*11, color.White, 2)
		}
	}
	g.text(dst, "Bag", px+u*16, py+u*18, u*14, rgb(0xc8d8ff), 0)
	for i := range g.inv {
		x, y := px+u*16+float64(i%4)*s, py+u*34+float64(i/4)*s
		c := color.RGBA{30, 34, 64, 230}
		if i == g.swapSel {
			c = shade(gold, .7)
		} else if i < 8 {
			c = color.RGBA{40, 46, 86, 230}
		}
		slot(x, y, s, c, g.inv[i].ID, g.inv[i].N)
		switch {
		case g.rtapped(x, y, s, s) || g.swapSel >= 0 && g.tapped(x, y, s, s):
			if g.swapSel < 0 {
				g.swapSel = i
			} else {
				g.inv[i], g.inv[g.swapSel] = g.inv[g.swapSel], g.inv[i]
				g.swapSel = -1
			}
		case g.tapped(x, y, s, s) && g.inv[i].ID != 0:
			if !g.addMix(g.inv[i].ID) {
				g.msg = "The crafting slots are full"
			}
		}
	}
	g.text(dst, "Click an item to craft with it.", px+u*16, py+u*34+4*s+u*8, u*11, rgb(0x8898c0), 0)
	g.text(dst, "Right-click two slots to swap them.", px+u*16, py+u*34+4*s+u*22, u*11, rgb(0x8898c0), 0)
	if g.swapSel >= 0 && g.button(dst, "Drop", px+u*16+4*s-u*70, py+u*34+4*s+u*32, u*70, u*24, true) {
		g.throwOut(g.swapSel, 99)
		g.swapSel = -1
	}
	if g.armor != 0 {
		g.text(dst, "Armor: "+items[g.armor].Name, px+u*16, py+u*34+4*s+u*40, u*12, color.White, 0)
	}
	// crafting: three slots, then the result if the items make something you know
	cx := px + u*16 + 4*s + u*20
	g.text(dst, "Crafting", cx, py+u*18, u*14, rgb(0xc8d8ff), 0)
	for j := range g.mix {
		x := cx + float64(j)*s
		slot(x, py+u*34, s, color.RGBA{60, 52, 34, 230}, g.mix[j], 0)
		if g.tapped(x, py+u*34, s, s) && g.mix[j] != 0 { // take it back
			g.give(g.mix[j], 1)
			g.mix[j] = 0
		}
	}
	ox := cx + 3*s + u*26
	g.text(dst, "=", ox-u*13, py+u*34+s/2, u*18, color.White, 1)
	out, n := 0, 0
	if i := g.match(); i >= 0 && g.meta.Known[recipes[i].Out.ID] {
		out, n = recipes[i].Out.ID, recipes[i].Out.N
	}
	slot(ox, py+u*34, s, color.RGBA{40, 60, 50, 230}, out, n)
	if out == 0 && g.mix != [3]int{} {
		g.text(dst, "?", ox+s/2, py+u*34+s/2, u*18, rgb(0xc8d8ff), 1)
	}
	if g.button(dst, "Craft", ox+s+u*8, py+u*38, u*80, s-u*6, g.mix != [3]int{}) {
		g.craft()
	}
	g.text(dst, g.msg, cx, py+u*34+s+u*12, u*12, rgb(0xffe0a0), 0)
	// recipe book: recipes you have made, and hints for the rest
	n = 0
	for _, r := range recipes {
		if g.meta.Known[r.Out.ID] {
			n++
		}
	}
	ry := py + u*34 + s + u*32
	g.text(dst, fmt.Sprintf("Recipe book %d/%d", n, len(recipes)), cx, ry, u*14, rgb(0xc8d8ff), 0)
	n = len(recipes)
	rh, rw, i := u*22, u*170, -1
	per := max(2, 2*int((py+ph-u*56-ry-u*14)/rh)) // recipes on a page
	pages := (n + per - 1) / per
	g.bookPage = min(g.bookPage, max(0, pages-1))
	if pages > 1 {
		g.text(dst, fmt.Sprintf("%d/%d", g.bookPage+1, pages), cx+rw*2-u*36, ry, u*11, rgb(0xc8d8ff), 1)
		if g.button(dst, "<", cx+rw*2-u*74, ry-u*10, u*22, u*20, g.bookPage > 0) {
			g.bookPage--
		}
		if g.button(dst, ">", cx+rw*2-u*20, ry-u*10, u*22, u*20, g.bookPage < pages-1) {
			g.bookPage++
		}
	}
	for _, r := range recipes {
		if i++; i/per != g.bookPage {
			continue
		}
		x, y := cx+float64(i%2)*(rw+u*8), ry+u*14+float64(i%per/2)*rh
		rrect(dst, x, y+u*1, rw, rh-u*2, u*4, color.RGBA{30, 34, 64, 230})
		known := g.meta.Known[r.Out.ID]
		for j, id := range r.In { // unknown recipes show only their first item
			if known || j == 0 {
				g.drawIcon(dst, id, x+u*12+float64(j)*u*22, y+rh/2, u*18, 0)
			} else {
				g.text(dst, "?", x+u*12+float64(j)*u*22, y+rh/2, u*12, rgb(0x8898c0), 1)
			}
		}
		g.text(dst, "=", x+u*76, y+rh/2, u*12, color.White, 1)
		if !known {
			g.text(dst, "?", x+u*96, y+rh/2, u*12, rgb(0x8898c0), 1)
			g.text(dst, map[int]string{2: "Uses 2 items", 3: "Uses 3 items"}[len(r.In)], x+u*108, y+rh/2, u*9, rgb(0x8898c0), 0)
			continue
		}
		g.drawIcon(dst, r.Out.ID, x+u*96, y+rh/2, u*18, 0)
		g.text(dst, items[r.Out.ID].Name, x+u*108, y+rh/2, u*9, rgb(0xc8d8ff), 0)
		if g.tapped(x, y, rw, rh) { // fill the slots from the bag
			g.clearMix()
			for _, id := range r.In {
				if !g.addMix(id) {
					g.msg = "You need more " + items[id].Name
				}
			}
		}
	}
	if g.button(dst, "Close", W/2-u*60, py+ph-u*48, u*120, u*38, true) {
		g.bag = false
	}
	if !g.bag {
		g.swapSel = -1
		g.clearMix()
	}
}
