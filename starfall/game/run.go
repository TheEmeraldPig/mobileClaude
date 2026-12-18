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
	Weapon           int
	ok               func(m *Meta) bool
}

var classes = []Class{
	{"Knight", "+40 health, stone sword", "", itSword1, nil},
	{"Ranger", "Faster, extra air jump, bombs", "", itSword0, nil},
	{"Mystic", "+40 mana, crystal wand, -20 health", "", itWand0, nil},
	{"Miner", "Gathers twice as fast, stone pick", "Break 100 trees, rocks or ores", itSword0, func(m *Meta) bool { return m.Mined >= 100 }},
	{"Hunter", "+25% damage, 6 bombs", "Defeat 150 creatures", itSword1, func(m *Meta) bool { return m.Kills >= 150 }},
	{"Cook", "Hunger drains half as fast, 3 roasts", "Cook 10 roasts", itSword0, func(m *Meta) bool { return m.Cooked >= 10 }},
	{"Starborn", "+30 health and mana, ember staff", "Win a run", itWand1, func(m *Meta) bool { return m.Wins >= 1 }},
}

func (c Class) unlocked(m *Meta) bool { return c.ok == nil || c.ok(m) }

// Pets are bought at camp and follow you through runs.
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
	px, py, pw := W/2-u*180, H/2-u*130, u*360
	g.panel(dst, px, py, pw, u*272)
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

// Camp: the clearing between runs, with the upgrade merchant, the pet keeper and the way out.
func (g *Game) enterCamp() {
	g.lv = genCamp()
	g.ents, g.shots, g.drops, g.parts, g.outside = nil, nil, nil, nil, nil
	g.pl = Body{X: 12, Y: g.lv.ground(12) - 2.1, W: .9, H: 2}
	g.inv, g.hp, g.maxHP, g.food, g.levelUps = [16]Stack{}, 100, 100, 100, 0
	g.spdMul, g.maxJumps, g.paused, g.bag = 1, g.meta.Up[3], false, false
	g.petX, g.petY = 10, g.lv.ground(10)
	g.buildSprites()
	g.st, g.camX, g.banner, g.bannerT = stPlay, -1e9, "Camp", 2.5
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
		case nd.K == nStation && nd.Ore == 0:
			return i, "F: Upgrades"
		case nd.K == nStation:
			return i, "F: Pets"
		}
	}
	return -1, ""
}

func (g *Game) interact() {
	i, _ := g.nearby()
	if i < 0 || !g.in.interact {
		return
	}
	switch nd := g.lv.nodes[i]; {
	case nd.K == nCave:
		l := g.lv
		l.nodes = append(l.nodes[:i:i], l.nodes[i+1:]...)
		g.outside = &saved{l, g.ents, g.drops, g.pl}
		g.lv = genCave(g.seed+i, l.idx)
		g.ents, g.drops, g.shots = nil, nil, nil
		g.pl.X, g.pl.Y = 4, g.lv.ground(4)-g.pl.H
		g.buildSprites()
		g.populate()
		g.camX, g.banner, g.bannerT = -1e9, "Hidden cave", 2.5
	case nd.Ore == 0:
		g.st = stShop
	default:
		g.petMenu = true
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
	W, H, u := float64(g.W), float64(g.H), g.u()
	px, py, pw := W/2-u*200, H*.14, u*400
	g.panel(dst, px, py, pw, u*300)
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

func (g *Game) drawClassPick(dst *ebiten.Image) {
	W, H, u := float64(g.W), float64(g.H), g.u()
	px, py, pw := W/2-u*290, H*.12, u*580
	g.panel(dst, px, py, pw, H*.76)
	g.text(dst, "Choose your class", W/2, py+u*20, u*18, gold, 1)
	for i, c := range classes {
		x, y := px+u*12+float64(i%4)*u*141, py+u*44+float64(i/4)*u*110
		ok := c.unlocked(&g.meta)
		if g.button(dst, c.Name, x, y, u*133, u*40, ok) {
			g.picking = false
			g.newRun(i)
		}
		desc := c.Desc
		if !ok {
			desc = "Locked: " + c.Lock
		}
		g.textWrap(dst, desc, x+u*66, y+u*54, u*10, u*128, rgb(0xa8b8d8))
	}
	if g.button(dst, "Back", W/2-u*50, py+H*.76-u*40, u*100, u*28, true) {
		g.picking = false
		g.pl.X -= 3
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
