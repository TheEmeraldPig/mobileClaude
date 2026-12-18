package game

import (
	"fmt"
	"image/color"
	"math"
	"math/rand"
	"strings"

	"github.com/hajimehoshi/ebiten/v2"
)

// Classes: the first three are open from the start, the rest unlock by playing.
type Class struct {
	Name, Desc, Lock string
	Stats            [4]int // health, damage, speed, magic, out of 5, for the new-run screen
	ok               func(m *Meta) bool
}

var classes = []Class{
	{"Knight", "+40 health", "", [4]int{5, 3, 2, 1}, nil},
	{"Ranger", "Faster, with an extra air jump", "", [4]int{3, 3, 5, 1}, nil},
	{"Mystic", "+40 mana, -20 health", "", [4]int{2, 2, 3, 5}, nil},
	{"Miner", "Gathers twice as fast", "Break 100 trees, rocks or ores", [4]int{3, 3, 3, 1}, func(m *Meta) bool { return m.Mined >= 100 }},
	{"Hunter", "+25% damage", "Defeat 150 creatures", [4]int{3, 5, 3, 1}, func(m *Meta) bool { return m.Kills >= 150 }},
	{"Cook", "Gets hungry half as fast", "Cook 10 roasts", [4]int{4, 2, 3, 2}, func(m *Meta) bool { return m.Cooked >= 10 }},
	{"Starborn", "+30 health and mana", "Win a run", [4]int{4, 3, 3, 4}, func(m *Meta) bool { return m.Wins >= 1 }},
}

// startOpts are the items you may begin a run with: nothing, or one of anything you have crafted.
func (g *Game) startOpts() []Stack {
	o := []Stack{{}}
	for _, r := range recipes {
		if g.meta.Known[r.Out.ID] {
			o = append(o, r.Out)
		}
	}
	return o
}

func (c Class) unlocked(m *Meta) bool { return c.ok == nil || c.ok(m) }

// Pets are bought from the title menu and follow you through runs.
var pets = []struct {
	Name, Desc, Sprite string
	Cost               int
	Fly                bool
	Col                color.RGBA
}{
	{"Fox", "Fetches drops from far away", "fox", 40, false, rgb(0xe08848)},
	{"Lumen", "A glowing sprite that lights your way", "lumen", 40, true, rgb(0x90ffe0)},
	{"Biter", "A beetle that bites nearby creatures", "beetle", 60, false, rgb(0x5a8ad8)},
	{"Owl", "Spots hidden caves from afar", "owl", 50, true, rgb(0xb08a60)},
}

func (g *Game) hasPet(name string) bool { return g.meta.Pet > 0 && pets[g.meta.Pet-1].Name == name }

func (g *Game) updatePet(dt float64) {
	if g.meta.Pet == 0 {
		return
	}
	p := pets[g.meta.Pet-1]
	cx, cy := center(&g.pl)
	g.petX += (cx - g.face*1.5 - g.petX) * math.Min(1, dt*4)
	if p.Fly {
		g.petY += (cy - 1.6 + math.Sin(g.time*3)*.3 - g.petY) * math.Min(1, dt*4)
	} else {
		g.petY = g.lv.ground(g.petX)
	}
	if g.petCd -= dt; p.Name == "Biter" && g.petCd <= 0 {
		for i := range g.ents {
			if ex, ey := center(&g.ents[i].Body); math.Hypot(ex-g.petX, ey-g.petY) < 4 {
				g.hurtEnt(&g.ents[i], 4+float64(g.plv)*1.5, g.petX)
				g.petX += (ex - g.petX) * .6
				g.petCd = .9
				break
			}
		}
	}
}

func (g *Game) drawPet(dst *ebiten.Image) {
	if g.meta.Pet == 0 {
		return
	}
	p := pets[g.meta.Pet-1]
	name := p.Sprite + []string{"1", "2"}[int(g.time*8)%2]
	y := g.sy(g.petY)
	if p.Fly {
		y += 4
	}
	blit(dst, spr(name, p.Col), g.sx(g.petX), y, 1, g.petX > g.pl.X+g.pl.W/2, 1)
}

// The route: three biomes of two columns of choices, then a boss. Each column offers two or three
// places to go next: fights, shops, rest stops and shrines.
const (
	rFight = iota
	rShop
	rRest
	rShrine
)

var routeNames = []string{"Fight", "Shop", "Rest", "Shrine"}

func (g *Game) makeRoute() {
	g.route, g.path, g.event = nil, nil, -1
	for c := 0; c < 9; c++ {
		col := []int{rFight}
		if c%3 != 2 {
			for n := 1 + rand.Intn(2); n > 0; n-- {
				col = append(col, []int{rFight, rShop, rRest, rShrine}[rand.Intn(4)])
			}
			rand.Shuffle(len(col), func(i, j int) { col[i], col[j] = col[j], col[i] })
		}
		g.route = append(g.route, col)
	}
}

func (g *Game) pickNode(j int) {
	c := len(g.path)
	g.path = append(g.path, j)
	switch g.route[c][j] {
	case rFight:
		g.loadLevel(c, j)
		g.st = stPlay
	case rShop:
		tier := c / 3
		g.stock = []Stack{{itSalve, 1}, {itBomb, 3}, {itRoast, 2}, {[]int{itPick2, itPick3, itPick4}[tier], 1}, {[]int{itSword2, itSword3, itSword4}[tier], 1}}
		g.price = []int{6, 8, 6, 25 + tier*10, 30 + tier*10}
		g.event = rShop
	default:
		g.event = g.route[c][j]
	}
}

func (g *Game) drawMap(dst *ebiten.Image) {
	W, H, u := float64(g.W), float64(g.H), g.u()
	g.panel(dst, W*.04, H*.06, W*.92, H*.88)
	g.text(dst, "Choose your path", W/2, H*.06+u*22, u*22, gold, 1)
	g.text(dst, fmt.Sprintf("Health %d/%d    Food %d    %d shards", int(g.hp), int(g.maxHP), int(g.food), g.shards), W/2, H*.06+u*44, u*12, rgb(0xc8d8ff), 1)
	colX := func(c int) float64 { return W*.1 + float64(c)*W*.8/8 }
	nodeY := func(c, j int) float64 { return H*.5 + (float64(j)-float64(len(g.route[c])-1)/2)*u*64 }
	for b := 0; b < 3; b++ {
		g.text(dst, biomeNames[b], colX(b*3+1), H*.27, u*12, rgb(0xa8b8d8), 1)
	}
	bw, bh := u*56, u*28
	for c, col := range g.route {
		for j, k := range col {
			x, y := colX(c), nodeY(c, j)
			if c+1 < len(g.route) && (c+1 > len(g.path) || c < len(g.path) && g.path[c] == j) {
				for k2 := range g.route[c+1] {
					line := alpha(rgb(0x6878a8), .6)
					if c < len(g.path) && c+1 < len(g.path) && g.path[c+1] == k2 {
						line = gold
					}
					x2, y2 := colX(c+1), nodeY(c+1, k2)
					for t := 0.0; t < 1; t += .04 {
						rrect(dst, x+(x2-x)*t, y+(y2-y)*t, 2, 2, 0, line)
					}
				}
			}
			label := routeNames[k]
			if c%3 == 2 {
				label = "Boss"
			}
			if c == len(g.path) && g.event < 0 {
				if g.button(dst, label, x-bw/2, y-bh/2, bw, bh, true) {
					g.pickNode(j)
				}
				continue
			}
			bg := color.RGBA{30, 34, 60, 240}
			if c < len(g.path) && g.path[c] == j {
				bg = shade(gold, .55)
			}
			rrect(dst, x-bw/2, y-bh/2, bw, bh, 6, bg)
			g.text(dst, label, x, y, u*12, rgb(0xc8d0e8), 1)
		}
	}
	if g.levelUps > 0 {
		g.drawLevelUp(dst)
		return
	}
	if g.event < 0 {
		return
	}
	pw := u * 360
	px, py := g.box(pw, u*272)
	switch g.event {
	case rShop:
		g.text(dst, "Wandering merchant", W/2, py+u*20, u*18, gold, 1)
		for i, s := range g.stock {
			y := py + u*44 + float64(i)*u*34
			g.drawIcon(dst, s.ID, px+u*28, y+u*14, u*20, 0)
			g.text(dst, fmt.Sprintf("%s x%d", items[s.ID].Name, s.N), px+u*48, y+u*14, u*12, color.White, 0)
			label := fmt.Sprintf("%d shards", g.price[i])
			if g.price[i] < 0 {
				label = "Sold"
			}
			if g.button(dst, label, px+pw-u*120, y, u*104, u*28, g.price[i] >= 0 && g.shards >= g.price[i]) && g.give(s.ID, s.N) {
				g.shards -= g.price[i]
				g.price[i] = -1
			}
		}
	case rRest:
		g.text(dst, "A quiet camp", W/2, py+u*20, u*18, gold, 1)
		g.text(dst, "Rest to heal and eat your fill.", W/2, py+u*60, u*12, color.White, 1)
		if g.button(dst, "Rest", W/2-u*70, py+u*90, u*140, u*36, true) {
			g.hp = math.Min(g.maxHP, g.hp+g.maxHP*.6)
			g.food, g.event = 100, -1
		}
	case rShrine:
		g.text(dst, "An old shrine", W/2, py+u*20, u*18, gold, 1)
		g.text(dst, "It asks for blood. It offers strength.", W/2, py+u*60, u*12, color.White, 1)
		if g.button(dst, "Offer 25 health", W/2-u*90, py+u*90, u*180, u*36, g.hp > 26) {
			g.hp -= 25
			g.levelUps++
			g.event = -1
		}
	}
	if g.button(dst, "Leave", W/2-u*60, py+u*226, u*120, u*32, true) {
		g.event = -1
	}
}

// toTitle ends whatever was going on and shows the title menu.
func (g *Game) toTitle() {
	g.ents, g.shots, g.drops, g.parts, g.outside = nil, nil, nil, nil, nil
	g.st, g.picking, g.petMenu, g.paused, g.bag, g.levelUps = stTitle, false, false, false, false, 0
	g.lv = genLevel(g.seed, 0)
	g.buildSprites()
	g.camX, g.camY = 10, 24
}

// nearby returns the cave or station the player is standing at.
func (g *Game) nearby() (int, string) {
	cx, cy := center(&g.pl)
	for i, nd := range g.lv.nodes {
		if math.Abs(nd.X-cx) > 1.4 || math.Abs(nd.Y-1-cy) > 2 {
			continue
		}
		switch {
		case nd.K == nCave:
			return i, "F: Explore the cave"
		}
	}
	return -1, ""
}

func (g *Game) interact() {
	i, _ := g.nearby()
	if i < 0 || !g.in.interact {
		return
	}
	if g.lv.nodes[i].K == nCave {
		l := g.lv
		l.nodes = append(l.nodes[:i:i], l.nodes[i+1:]...)
		g.outside = &saved{l, g.ents, g.drops, g.pl}
		g.lv = genCave(g.seed+i, l.idx)
		g.ents, g.drops, g.shots = nil, nil, nil
		g.pl.X, g.pl.Y = 4, g.lv.ground(4)-g.pl.H
		g.buildSprites()
		g.populate()
		g.camX, g.banner, g.bannerT = -1e9, "Hidden cave", 2.5
	}
}

type saved struct {
	lv    *Level
	ents  []Ent
	drops []Drop
	pl    Body
}

func (g *Game) leaveCave() {
	o := g.outside
	g.lv, g.ents, g.drops, g.pl, g.outside, g.shots = o.lv, o.ents, o.drops, o.pl, nil, nil
	g.buildSprites()
	g.camX = -1e9
}

func (g *Game) drawPetMenu(dst *ebiten.Image) {
	W, u := float64(g.W), g.u()
	pw := u * 400
	px, py := g.box(pw, u*300)
	g.text(dst, "Pet keeper", W/2, py+u*20, u*20, gold, 1)
	g.text(dst, fmt.Sprintf("%d star shards", g.meta.Shards), W/2, py+u*40, u*12, gold, 1)
	for i, p := range pets {
		y := py + u*58 + float64(i)*u*46
		blit(dst, spr(p.Sprite+"1", p.Col), px+u*30, y+u*30, 2, false, 1)
		g.text(dst, p.Name, px+u*58, y+u*12, u*14, color.White, 0)
		g.text(dst, p.Desc, px+u*58, y+u*28, u*10, rgb(0xa8b8d8), 0)
		label, on := fmt.Sprintf("%d shards", p.Cost), g.meta.Shards >= p.Cost
		if g.meta.PetOwned[i] {
			label, on = "Take along", g.meta.Pet != i+1
			if !on {
				label = "With you"
			}
		}
		if g.button(dst, label, px+pw-u*120, y+u*6, u*104, u*30, on) {
			if !g.meta.PetOwned[i] {
				g.meta.Shards -= p.Cost
				g.meta.PetOwned[i] = true
			}
			g.meta.Pet = i + 1
			g.Save()
		}
	}
	if g.button(dst, "Close", W/2-u*60, py+u*256, u*120, u*32, true) {
		g.petMenu = false
	}
}

// drawClassPick is the new-run screen: flip through classes and the item you start with.
func (g *Game) drawClassPick(dst *ebiten.Image) {
	W, u := float64(g.W), g.u()
	pw := u * 560
	px, py := g.box(pw, u*310)
	g.text(dst, "New run", W/2, py+u*20, u*20, gold, 1)
	m := &g.meta
	opts := g.startOpts()
	m.Class, m.Start = (m.Class+len(classes))%len(classes), (m.Start+len(opts))%len(opts)
	c, start := classes[m.Class], opts[m.Start]
	ok := c.unlocked(m)
	dim := rgb(0x8890a8)
	// a flip-through picker: arrows either side of a framed preview
	picker := func(label string, cx float64, n *int, draw func(cx, cy float64)) {
		g.text(dst, label, cx, py+u*48, u*12, dim, 1)
		rrect(dst, cx-u*56, py+u*60, u*112, u*112, u*6, color.RGBA{8, 10, 24, 200})
		draw(cx, py+u*116)
		if g.button(dst, "<", cx-u*96, py+u*96, u*32, u*40, true) {
			*n--
		}
		if g.button(dst, ">", cx+u*64, py+u*96, u*32, u*40, true) {
			*n++
		}
	}
	lx, rx := px+u*170, px+u*430
	picker("Class", lx, &m.Class, func(cx, cy float64) {
		if g.heroImg == nil {
			g.heroImg = ebiten.NewImage(48, 44)
		}
		g.heroImg.Clear()
		mx, my := ebiten.CursorPosition()
		ps := pose{f: 1, walk: g.time * 7, speed: 4, br: 1, col: classCols[m.Class], aim: 10, item: start.ID,
			lookX: float64(mx)/g.uiK - cx, lookY: float64(my)/g.uiK - cy}
		if !ok {
			ps.br = .12
		}
		if ps.item != 0 && items[ps.item].Kind > kMat && items[ps.item].Kind < kBomb {
			ps.aim = -.5
		} else {
			ps.item = 0
		}
		g.drawHero(g.heroImg, 24, 40, ps)
		blit(dst, g.heroImg, cx, cy+u*46, int(math.Max(1, math.Round(u*3))), false, 1)
	})
	nameCol := color.Color(color.White)
	if !ok {
		nameCol = dim
	}
	g.text(dst, c.Name, lx, py+u*188, u*18, nameCol, 1)
	if ok {
		g.text(dst, c.Desc, lx, py+u*206, u*11, rgb(0xa8b8d8), 1)
		for i, st := range []string{"Health", "Damage", "Speed", "Magic"} {
			y := py + u*222 + float64(i)*u*13
			g.text(dst, st, lx-u*14, y, u*10, dim, 2)
			for k := 0; k < 5; k++ {
				col := color.RGBA{40, 44, 70, 255}
				if k < c.Stats[i] {
					col = classCols[m.Class]
				}
				rrect(dst, lx-u*6+float64(k)*u*14, y-u*4, u*11, u*8, 0, col)
			}
		}
	} else {
		g.textWrap(dst, "Locked: "+c.Lock, lx, py+u*210, u*11, u*200, rgb(0xff9a8a))
	}
	picker("Starting item", rx, &m.Start, func(cx, cy float64) {
		if start.ID != 0 {
			g.drawIcon(dst, start.ID, cx, cy, u*56, 0)
		}
	})
	name := "Nothing"
	if start.ID != 0 {
		name = items[start.ID].Name
		if start.N > 1 {
			name += fmt.Sprintf(" x%d", start.N)
		}
	}
	g.text(dst, name, rx, py+u*188, u*18, color.White, 1)
	g.textWrap(dst, "Everything you craft can be picked here for later runs. You can always punch trees.", rx, py+u*210, u*10, u*200, dim)
	if g.button(dst, "Back", px+u*16, py+u*268, u*100, u*30, true) {
		g.picking = false
	}
	if g.button(dst, "Start", px+pw-u*156, py+u*264, u*140, u*36, ok) {
		g.picking = false
		g.Save()
		g.newRun(m.Class)
	}
}

// textWrap centres text on x, breaking it into lines no wider than w.
func (g *Game) textWrap(dst *ebiten.Image, s string, x, y, size, w float64, c color.Color) {
	line := ""
	for _, word := range append(strings.Fields(s), "") {
		if word == "" || len(line)+len(word)+1 > int(w/(size*.55)) {
			g.text(dst, line, x, y, size, c, 1)
			y += size * 1.3
			line = ""
		}
		if line != "" {
			line += " "
		}
		line += word
	}
}
