package game

import (
	"fmt"
	"image/color"
	"math"
	"math/rand"
)

// Items
const (
	itNone = iota
	itWood
	itStone
	itCopper
	itIron
	itCrystal
	itEmber
	itGel
	itFiber
	itBomb
	itSalve
	itPick0
	itPick1
	itPick2
	itPick3
	itPick4
	itSword0
	itSword1
	itSword2
	itSword3
	itSword4
	itWand0
	itWand1
	itArmor0
	itArmor1
	itArmor2
	itBerry
	itMeat
	itRoast
	itBandage
	itJam
	itStew
	itBarkArmor
	itStoneArmor
	itRod
	itBlast
	itGSalve
	itEmberSword
	itEmberArmor
	nItems
)

const (
	kMat = iota
	kPick
	kSword
	kWand
	kBomb
	kHeal
	kArmor
	kFood
)

type Item struct {
	Name string
	Kind int
	Pow  float64 // pick tier, sword damage, wand damage, heal, armor, food
	Col  color.RGBA
}

func rgb(c uint32) color.RGBA { return color.RGBA{uint8(c >> 16), uint8(c >> 8), uint8(c), 255} }

var tierCol = []color.RGBA{rgb(0xa8784a), rgb(0x9aa0a8), rgb(0xe08a4a), rgb(0xd8dde6), rgb(0x6ff0ff)}

var items = [nItems]Item{
	{}, {"Wood", kMat, 0, rgb(0xb07a48)}, {"Stone", kMat, 0, rgb(0x8d93a0)},
	{"Copper", kMat, 0, rgb(0xe08a4a)}, {"Iron", kMat, 0, rgb(0xd8dde6)},
	{"Crystal", kMat, 0, rgb(0x6ff0ff)}, {"Ember", kMat, 0, rgb(0xff7a2a)},
	{"Gel", kMat, 0, rgb(0x7ce07a)}, {"Fiber", kMat, 0, rgb(0xc4e070)},
	{"Bomb", kBomb, 30, rgb(0x404858)},
	{"Salve", kHeal, 35, rgb(0xff5a7a)},
	{"Wood Pick", kPick, 0, tierCol[0]}, {"Stone Pick", kPick, 1, tierCol[1]},
	{"Copper Pick", kPick, 2, tierCol[2]}, {"Iron Pick", kPick, 3, tierCol[3]},
	{"Crystal Pick", kPick, 4, tierCol[4]},
	{"Wood Sword", kSword, 5, tierCol[0]}, {"Stone Sword", kSword, 8, tierCol[1]},
	{"Copper Sword", kSword, 12, tierCol[2]}, {"Iron Sword", kSword, 17, tierCol[3]},
	{"Crystal Sword", kSword, 24, tierCol[4]},
	{"Crystal Wand", kWand, 11, rgb(0x6ff0ff)}, {"Ember Staff", kWand, 20, rgb(0xff7a2a)},
	{"Copper Armor", kArmor, 3, tierCol[2]}, {"Iron Armor", kArmor, 6, tierCol[3]},
	{"Crystal Armor", kArmor, 10, tierCol[4]},
	{"Berries", kFood, 15, rgb(0xd04a8a)}, {"Raw Meat", kFood, 20, rgb(0xe07070)},
	{"Roast", kFood, 50, rgb(0xb0602a)},
	{"Bandage", kHeal, 15, rgb(0xe8e0d0)}, {"Berry Jam", kFood, 35, rgb(0xa02a6a)},
	{"Stew", kFood, 90, rgb(0xc07a3a)}, {"Bark Armor", kArmor, 1, tierCol[0]},
	{"Stone Armor", kArmor, 2, tierCol[1]}, {"Spark Rod", kWand, 6, rgb(0x7ce07a)},
	{"Blast Bomb", kBomb, 60, rgb(0x803020)}, {"Greater Salve", kHeal, 80, rgb(0xff3a9a)},
	{"Ember Sword", kSword, 32, rgb(0xff7a2a)}, {"Ember Armor", kArmor, 14, rgb(0xff7a2a)},
}

// basicRecipes are in the recipe book from the start.
var basicRecipes = []int{itSword0, itPick0, itRoast, itBandage}

type Stack struct{ ID, N int }

type Recipe struct {
	Out Stack
	In  []int // one item per crafting slot
}

// Crafting is done by putting up to three items in the crafting slots. Each recipe's set of items
// is its own, and recipes appear in the book once you have made them.
var recipes = []Recipe{
	{Stack{itSword0, 1}, []int{itWood, itWood}},
	{Stack{itPick0, 1}, []int{itWood, itWood, itStone}},
	{Stack{itBandage, 2}, []int{itFiber, itFiber}},
	{Stack{itJam, 1}, []int{itBerry, itBerry}},
	{Stack{itStew, 1}, []int{itMeat, itMeat, itBerry}},
	{Stack{itBarkArmor, 1}, []int{itWood, itWood, itFiber}},
	{Stack{itStoneArmor, 1}, []int{itStone, itStone, itStone}},
	{Stack{itRod, 1}, []int{itWood, itCopper, itGel}},
	{Stack{itBlast, 2}, []int{itGel, itEmber, itStone}},
	{Stack{itGSalve, 1}, []int{itSalve, itGel, itCrystal}},
	{Stack{itEmberSword, 1}, []int{itFiber, itEmber, itEmber}},
	{Stack{itEmberArmor, 1}, []int{itEmber, itEmber, itEmber}},
	{Stack{itRoast, 1}, []int{itMeat, itWood}},
	{Stack{itSalve, 1}, []int{itFiber, itGel, itBerry}},
	{Stack{itBomb, 3}, []int{itGel, itStone, itStone}},
	{Stack{itPick1, 1}, []int{itWood, itStone, itStone}},
	{Stack{itSword1, 1}, []int{itFiber, itStone, itStone}},
	{Stack{itPick2, 1}, []int{itWood, itCopper, itCopper}},
	{Stack{itSword2, 1}, []int{itFiber, itCopper, itCopper}},
	{Stack{itArmor0, 1}, []int{itCopper, itCopper, itCopper}},
	{Stack{itPick3, 1}, []int{itWood, itIron, itIron}},
	{Stack{itSword3, 1}, []int{itFiber, itIron, itIron}},
	{Stack{itArmor1, 1}, []int{itIron, itIron, itIron}},
	{Stack{itWand0, 1}, []int{itWood, itCrystal, itCrystal}},
	{Stack{itPick4, 1}, []int{itIron, itCrystal, itCrystal}},
	{Stack{itSword4, 1}, []int{itFiber, itCrystal, itCrystal}},
	{Stack{itArmor2, 1}, []int{itCrystal, itCrystal, itCrystal}},
	{Stack{itWand1, 1}, []int{itCrystal, itEmber, itEmber}},
}

func (g *Game) count(id int) (n int) {
	for _, s := range g.inv {
		if s.ID == id {
			n += s.N
		}
	}
	return
}

func (g *Game) take(id, n int) {
	for i := range g.inv {
		if g.inv[i].ID == id {
			k := min(n, g.inv[i].N)
			g.inv[i].N -= k
			n -= k
			if g.inv[i].N == 0 {
				g.inv[i].ID = 0
			}
		}
	}
}

func (g *Game) give(id, n int) bool {
	stackable := items[id].Kind == kMat || items[id].Kind == kBomb || items[id].Kind == kHeal || items[id].Kind == kFood
	for i := range g.inv {
		if stackable && g.inv[i].ID == id {
			g.inv[i].N += n
			return true
		}
	}
	for i := range g.inv {
		if g.inv[i].ID == 0 {
			g.inv[i] = Stack{id, n}
			return true
		}
	}
	return false
}

// match finds the recipe made of exactly the items in the crafting slots, in any order.
func (g *Game) match() int {
	key := func(ids []int) [nItems]int {
		var k [nItems]int
		for _, id := range ids {
			k[id]++
		}
		return k
	}
	have := key(g.mix[:])
	if have[0] == 3 {
		return -1
	}
	have[0] = 0
	for i, r := range recipes {
		if key(r.In) == have {
			return i
		}
	}
	return -1
}

// addMix moves one of an item from the bag into the first empty crafting slot.
func (g *Game) addMix(id int) bool {
	for j := range g.mix {
		if g.mix[j] == 0 && g.count(id) > 0 {
			g.take(id, 1)
			g.mix[j] = id
			return true
		}
	}
	return false
}

// clearMix puts the crafting slots' items back in the bag.
func (g *Game) clearMix() {
	for j, id := range g.mix {
		if id != 0 && !g.give(id, 1) {
			g.dropItem(g.pl.X, g.pl.Y, id, 1)
		}
		g.mix[j] = 0
	}
}

// craft uses up the items in the slots if they make something; a new recipe goes in the book.
func (g *Game) craft() {
	i := g.match()
	if i < 0 {
		g.msg = "Nothing happens..."
		g.sound("fail")
		return
	}
	r := recipes[i]
	g.mix = [3]int{}
	g.sound("craft")
	if !g.give(r.Out.ID, r.Out.N) {
		g.dropItem(g.pl.X, g.pl.Y, r.Out.ID, r.Out.N)
	}
	if r.Out.ID == itRoast {
		g.meta.Cooked++
	}
	g.msg = "Made " + items[r.Out.ID].Name + "!"
	if !g.meta.Known[r.Out.ID] {
		g.meta.Known[r.Out.ID] = true
		g.msg = "New recipe: " + items[r.Out.ID].Name + "!"
		g.Save()
	}
}

// Creatures
const (
	aiHop = iota
	aiWalk
	aiFly
	aiShoot
	aiBoar
	aiQueen
	aiStar
)

type Kind struct {
	Name          string
	W, H, HP, Dmg float64
	Spd           float64
	AI            int
	Col           color.RGBA
	XP, Shards    int
	Drop          int
}

var kinds = []Kind{
	{"Gloop", 1.1, .9, 14, 8, 5, aiHop, rgb(0x6ad86a), 3, 1, itGel},
	{"Buzzer", .9, .7, 10, 7, 4.5, aiFly, rgb(0xe8c040), 3, 1, itFiber},
	{"Tusker", 1.6, 1.2, 30, 12, 3.5, aiWalk, rgb(0x9a6a4a), 6, 2, itFiber},
	{"Sporeling", 1, 1.2, 24, 11, 3.2, aiWalk, rgb(0xb070e0), 5, 2, itGel},
	{"Glowmoth", 1.1, .8, 20, 10, 5, aiShoot, rgb(0x70f0d0), 6, 2, itFiber},
	{"Cinder Wisp", .9, .9, 30, 14, 4, aiShoot, rgb(0xff8040), 8, 3, itEmber},
	{"Shardling", 1.3, 1.5, 60, 18, 2.8, aiWalk, rgb(0x70d8ff), 10, 3, itCrystal},
	{"Thornback", 4, 3, 320, 20, 5, aiBoar, rgb(0x8a5a3a), 60, 25, itIron},
	{"Spore Queen", 3.4, 3.4, 520, 18, 3, aiQueen, rgb(0xc080ff), 90, 40, itCrystal},
	{"The Fallen Star", 3, 3, 800, 24, 6, aiStar, rgb(0xffe080), 150, 80, 0},
}

var biomeFoes = [][]int{{0, 0, 1, 2}, {3, 4, 0, 3}, {5, 6, 3, 5}}

type Ent struct {
	Body
	K               int
	HP, T, T2, Hurt float64
	Dir             float64
	Leap            bool
}

type Shot struct {
	X, Y, VX, VY, R, Dmg, Grav, Life float64
	Friendly                         bool
	Kind                             int // 0 bolt, 1 bomb, 2 fireball, 3 enemy orb
	Col                              color.RGBA
}

type Drop struct {
	Body
	ID, N  int
	Wait   float64 // can't be picked up until this runs out
	Thrown bool    // dropped by the player: not pulled in, only picked up by walking onto it
}

type Part struct {
	X, Y, VX, VY, Life, Max, Size, Grav float64
	Col                                 color.RGBA
	Text                                string
}

func (g *Game) burst(x, y float64, n int, c color.RGBA, spd float64) {
	for i := 0; i < n; i++ {
		a, v := rand.Float64()*6.28, spd*(.3+rand.Float64())
		g.parts = append(g.parts, Part{x, y, math.Cos(a) * v, math.Sin(a) * v, 0, .4 + rand.Float64()*.5, .08 + rand.Float64()*.12, 8, c, ""})
	}
}

func (g *Game) popText(x, y float64, s string, c color.RGBA) {
	g.parts = append(g.parts, Part{x, y, 0, -2.5, 0, .9, 0, 0, c, s})
}

func (g *Game) spawn(k int, x, y float64) {
	kd := kinds[k]
	hp := kd.HP * (1 + .12*float64(g.lv.idx))
	g.ents = append(g.ents, Ent{Body: Body{X: x - kd.W/2, Y: y - kd.H, W: kd.W, H: kd.H}, K: k, HP: hp, T: rand.Float64() * 2, Dir: -1})
}

func (g *Game) populate() {
	l := g.lv
	if l.boss {
		g.spawn(7+l.biome, float64(l.W)-20, 20)
		return
	}
	foes := biomeFoes[l.biome]
	for x := 24.0; x < float64(l.W)-6; x += 7 + rand.Float64()*6 {
		g.spawn(foes[rand.Intn(len(foes))], x, l.ground(x)-.2)
	}
}

func (g *Game) shoot(x, y, tx, ty, spd float64, s Shot) {
	d := math.Hypot(tx-x, ty-y) + 1e-6
	s.X, s.Y, s.VX, s.VY = x, y, (tx-x)/d*spd, (ty-y)/d*spd
	if s.Life == 0 {
		s.Life = 3
	}
	g.shots = append(g.shots, s)
}

func center(b *Body) (float64, float64) { return b.X + b.W/2, b.Y + b.H/2 }

func (g *Game) hurtPlayer(dmg, fromX float64) {
	if g.inv0 > 0 || g.hp <= 0 {
		return
	}
	if g.armor > 0 {
		dmg = math.Max(1, dmg-items[g.armor].Pow)
	}
	g.hp -= dmg
	g.inv0 = .8
	g.sound("hurt")
	g.shake = .25
	px, py := center(&g.pl)
	g.pl.VX = math.Copysign(9, px-fromX)
	g.pl.VY = -7
	g.popText(px, py-1, fmt.Sprint(int(dmg)), rgb(0xff6060))
	g.burst(px, py, 10, rgb(0xff6060), 6)
}

func (g *Game) hurtEnt(e *Ent, dmg, fromX float64) {
	dmg *= g.dmgMul
	e.HP -= dmg
	e.Hurt = .15
	g.sound("hit")
	cx, cy := center(&e.Body)
	if kinds[e.K].AI < aiBoar {
		e.VX = math.Copysign(7, cx-fromX)
		e.VY = -5
	}
	g.popText(cx, e.Y-.3, fmt.Sprint(int(dmg)), rgb(0xffffff))
	g.burst(cx, cy, 6, kinds[e.K].Col, 5)
}

func (g *Game) explode(x, y, r, dmg float64) {
	g.shake = .4
	g.sound("boom")
	g.burst(x, y, 40, rgb(0xffa040), 10)
	for i := range g.ents {
		if cx, cy := center(&g.ents[i].Body); math.Hypot(cx-x, cy-y) < r+1 {
			g.hurtEnt(&g.ents[i], dmg, x)
		}
	}
}

func (g *Game) dropItem(x, y float64, id, n int) {
	g.drops = append(g.drops, Drop{Body{X: x, Y: y, W: .4, H: .4, VX: rand.Float64()*3 - 1.5, VY: -4}, id, n, 0, false})
}

// throwOut drops n of bag slot i in front of the player.
func (g *Game) throwOut(i, n int) {
	s := &g.inv[i]
	if s.ID == 0 {
		return
	}
	n = min(n, s.N)
	cx, cy := center(&g.pl)
	g.drops = append(g.drops, Drop{Body{X: cx, Y: cy - .5, W: .4, H: .4, VX: g.face * 7, VY: -6}, s.ID, n, 1, true})
	if s.N -= n; s.N == 0 {
		s.ID = 0
	}
	g.sound("swing")
}

func (g *Game) killEnt(e *Ent) {
	kd := kinds[e.K]
	cx, cy := center(&e.Body)
	g.burst(cx, cy, 24, kd.Col, 8)
	g.sound("kill")
	g.xp += kd.XP
	g.meta.Kills++
	g.dropItem(cx, cy, -1, kd.Shards)
	if id := g.inv[g.sel].ID; id == 0 || items[id].Kind == kMat {
		g.meta.Punched++
	}
	if kd.Drop != 0 {
		g.dropItem(cx, cy, kd.Drop, 1+rand.Intn(2))
	}
	if kd.AI < aiBoar && rand.Float64() < .4 {
		g.dropItem(cx, cy, itMeat, 1)
	}
	if kd.AI >= aiBoar {
		g.meta.Bosses++
		g.lv.portal = true
		g.banner, g.bannerT = kd.Name+" defeated!", 3
		for i := 0; i < 6; i++ {
			g.dropItem(cx, cy, kd.Drop, 2)
		}
		if g.lv.idx == 8 {
			g.endT = 2.5
		}
	}
	for g.xp >= g.xpNext {
		g.xp -= g.xpNext
		g.plv++
		g.xpNext = 10 + g.plv*8
		g.levelUps++
		g.sound("level")
	}
}

func (g *Game) updateEnts(dt float64) {
	l := g.lv
	px, py := center(&g.pl)
	for i := 0; i < len(g.ents); i++ {
		e := &g.ents[i]
		kd := kinds[e.K]
		cx, cy := center(&e.Body)
		dx, dy := px-cx, py-cy
		dist := math.Hypot(dx, dy)
		e.T -= dt
		e.Hurt -= dt
		if dx != 0 && dist < 18 {
			e.Dir = math.Copysign(1, dx)
		}
		fly := kd.AI == aiFly || kd.AI == aiShoot || kd.AI == aiQueen || kd.AI == aiStar
		enraged := e.HP < kd.HP*(1+.12*float64(l.idx))/2
		switch kd.AI {
		case aiHop:
			if e.Ground {
				e.VX *= .8
				if e.T < 0 && dist < 16 {
					e.VX, e.VY, e.T = e.Dir*kd.Spd, -12, 1+rand.Float64()*.6
				}
			}
		case aiWalk, aiBoar:
			if e.Leap && e.Ground { // the boss lands with a shockwave
				e.Leap = false
				for _, d := range []float64{-1, 1} {
					g.shots = append(g.shots, Shot{cx, e.Y + e.H - .5, d * 10, 0, .5, 14, 0, 1.4, false, 3, rgb(0xffb060)})
				}
				g.shake = .35
			}
			if dist < 18 {
				spd := kd.Spd
				if e.T2 > 0 {
					spd *= 2.4
					e.T2 -= dt
				} else if e.T < 0 && dist < 9 && e.Ground {
					e.T, e.T2 = 2.2, .8
					if kd.AI == aiBoar && rand.Intn(2) == 0 {
						e.VY, e.T2, e.Leap = -18, 0, true
					}
					if enraged {
						e.T = 1.3
					}
				}
				e.VX += (e.Dir*spd - e.VX) * math.Min(1, dt*6)
				if e.Wall && e.Ground {
					e.VY = -12
				}
			} else {
				e.VX *= .9
			}
		case aiFly, aiShoot, aiQueen, aiStar:
			tx, ty := px, py
			if kd.AI != aiFly {
				ty -= 5
				tx -= e.Dir * 5
			}
			if dist < 20 {
				d := math.Hypot(tx-cx, ty-cy) + .1
				spd := kd.Spd
				if enraged {
					spd *= 1.4
				}
				e.VX += ((tx-cx)/d*spd - e.VX) * dt * 2
				e.VY += ((ty-cy)/d*spd + math.Sin(g.time*3+float64(i))*2 - e.VY) * dt * 2
			} else {
				e.VX, e.VY = e.VX*.95, e.VY*.95
			}
			if e.T < 0 && dist < 16 {
				switch kd.AI {
				case aiShoot:
					g.shoot(cx, cy, px, py, 9, Shot{R: .3, Dmg: kd.Dmg * .8, Kind: 3, Col: kd.Col})
					e.T = 2 + rand.Float64()
				case aiQueen:
					for a := 0.0; a < 6.28; a += 6.28 / 10 {
						g.shoot(cx, cy, cx+math.Cos(a+g.time), cy+math.Sin(a+g.time), 7, Shot{R: .35, Dmg: 14, Kind: 3, Col: kd.Col})
					}
					if len(g.ents) < 7 {
						g.spawn(3, cx, cy+2)
					}
					e.T = 3
				case aiStar:
					if rand.Intn(2) == 0 {
						for a := 0.0; a < 6.28; a += 6.28 / 14 {
							g.shoot(cx, cy, cx+math.Cos(a), cy+math.Sin(a), 8, Shot{R: .35, Dmg: 16, Kind: 3, Col: kd.Col})
						}
					} else {
						e.VX, e.VY = dx/dist*22, dy/dist*22
					}
					e.T = 2.2
				}
				if enraged {
					e.T *= .6
				}
			}
		}
		if !fly {
			e.VY = math.Min(e.VY+38*dt, 24)
		}
		l.move(&e.Body, dt)
		if g.pl.X < e.X+e.W && g.pl.X+g.pl.W > e.X && g.pl.Y < e.Y+e.H && g.pl.Y+g.pl.H > e.Y {
			g.hurtPlayer(kd.Dmg*(1+.08*float64(l.idx)), cx)
		}
		if e.HP <= 0 {
			g.killEnt(e)
			g.ents = append(g.ents[:i], g.ents[i+1:]...)
			i--
		}
	}
}

func (g *Game) updateShots(dt float64) {
	px, py := center(&g.pl)
	for i := 0; i < len(g.shots); i++ {
		s := &g.shots[i]
		s.VY += s.Grav * dt
		s.X += s.VX * dt
		s.Y += s.VY * dt
		s.Life -= dt
		dead := s.Life <= 0 || (s.Y > g.lv.ground(s.X) && s.Kind != 3)
		if s.Friendly {
			for j := range g.ents {
				e := &g.ents[j]
				if s.X > e.X-s.R && s.X < e.X+e.W+s.R && s.Y > e.Y-s.R && s.Y < e.Y+e.H+s.R {
					if s.Kind == 0 {
						g.hurtEnt(e, s.Dmg, s.X-s.VX)
					}
					dead = true
					break
				}
			}
		} else if math.Hypot(s.X-px, s.Y-py) < s.R+.5 {
			g.hurtPlayer(s.Dmg, s.X-s.VX)
			dead = true
		}
		if dead {
			switch s.Kind {
			case 1:
				g.explode(s.X, s.Y, 2.6, s.Dmg)
			case 2:
				g.explode(s.X, s.Y, 1.6, s.Dmg)
			default:
				g.burst(s.X, s.Y, 6, s.Col, 4)
			}
			g.shots = append(g.shots[:i], g.shots[i+1:]...)
			i--
		}
	}
}

func (g *Game) updateDrops(dt float64) {
	px, py := center(&g.pl)
	for i := 0; i < len(g.drops); i++ {
		d := &g.drops[i]
		cx, cy := center(&d.Body)
		if d.Wait -= dt; d.Wait > 0 {
		} else if dist := math.Hypot(px-cx, py-cy); dist < g.magnet() && (!d.Thrown || dist < 1.3) {
			// glide straight in, faster as it nears: no orbiting
			step := math.Min(dist, (6+(g.magnet()-dist)*5)*dt)
			d.X += (px - cx) / dist * step
			d.Y += (py - cy) / dist * step
			d.VX, d.VY = 0, 0
			if dist < 1.3 && (d.ID < 0 || g.give(d.ID, d.N)) {
				if d.ID < 0 {
					g.shards += d.N
					g.sound("coin")
					g.popText(px, py-1.2, fmt.Sprintf("+%d shards", d.N), rgb(0xffe080))
				} else {
					g.popText(px, py-1.2, fmt.Sprintf("+%d %s", d.N, items[d.ID].Name), rgb(0xe0f0ff))
					g.sound("pick")
				}
				g.drops = append(g.drops[:i], g.drops[i+1:]...)
				i--
			}
			continue
		}
		d.VY = math.Min(d.VY+30*dt, 20)
		d.VX *= .95
		g.lv.move(&d.Body, dt)
	}
}

// Player
func (g *Game) updatePlayer(dt float64) {
	in, l, p := &g.in, g.lv, &g.pl
	spd := 7.5 * g.spdMul
	k := 12.0
	if !p.Ground {
		k = 6
	}
	p.VX += (in.moveX*spd - p.VX) * math.Min(1, dt*k)
	if in.moveX != 0 {
		g.face = math.Copysign(1, in.moveX)
	}
	if !g.touch { // face the mouse
		g.face = math.Copysign(1, in.ax-(p.X+p.W/2))
	}
	g.walkT += math.Abs(p.VX) * dt * 1.7
	if p.Ground {
		g.jumps = g.maxJumps
	}
	if in.jump && (p.Ground || g.jumps > 0) {
		if !p.Ground {
			g.jumps--
			g.burst(p.X+p.W/2, p.Y+p.H, 10, rgb(0xa0e0ff), 4)
		}
		p.VY = -14.5
		g.sound("jump")
	}
	if !in.jumpHeld && p.VY < -5 {
		p.VY = -5
	}
	p.VY = math.Min(p.VY+38*dt, 24)
	wasAir := !p.Ground
	l.move(p, dt)
	if wasAir && p.Ground {
		g.squash = .2
		g.dust(6)
	}
	if g.stepT -= dt; p.Ground && math.Abs(p.VX) > 2 && g.stepT < 0 {
		g.stepT = .22
		g.dust(2)
	}
	g.inv0 -= dt
	g.useCd -= dt
	for i := range l.nodes {
		l.nodes[i].Shake = math.Max(0, l.nodes[i].Shake-dt)
	}
	g.swing -= dt
	g.mana = math.Min(g.maxMana, g.mana+6*dt)
	g.food = math.Max(0, g.food-dt*.5*g.hunger)
	if g.food > 0 {
		g.hp = math.Min(g.maxHP, g.hp+g.regen*dt)
	} else if g.hp > 0 { // starving
		g.hp -= 2 * dt
	}
	cx, cy := center(p)
	for i := 0; i < len(l.nodes); i++ { // chests open on touch
		if nd := l.nodes[i]; nd.K == nChest && math.Abs(nd.X-cx) < .9 && math.Abs(nd.Y-.5-cy) < 1.2 {
			for _, id := range []int{itSalve, itBomb, oreByBiome[l.biome][1]} {
				g.dropItem(nd.X, nd.Y-1, id, 1+rand.Intn(3))
			}
			g.dropItem(nd.X, nd.Y-1, -1, 5+l.idx*2)
			g.burst(nd.X, nd.Y-.5, 30, rgb(0xffd060), 7)
			g.sound("coin")
			l.nodes = append(l.nodes[:i], l.nodes[i+1:]...)
			i--
		}
	}
	if l.portal && math.Abs(cx-l.exitX) < 1 && math.Abs(cy-(l.exitY-1.2)) < 1.6 {
		g.nextLevel = true
	}
	if !in.use {
		return
	}
	g.face = math.Copysign(1, in.ax-cx)
	sel := g.inv[g.sel]
	it := items[sel.ID]
	reach := 5.0
	switch it.Kind {
	case kMat: // bare hands: punch creatures, or slowly break trees and rocks
		if g.useCd <= 0 && !g.strike(2*float64(1+2*b2i(g.is("Brawler"))), 1.8, .35) {
			g.gather(-1, 2.5)
		}
	case kPick:
		g.gather(it.Pow, reach)
	case kSword:
		g.strike(it.Pow, 2.4, .38)
	case kWand:
		cost := 6 + it.Pow*.4
		if g.useCd > 0 || g.mana < cost {
			return
		}
		g.mana -= cost
		g.sound("cast")
		g.useCd = .3
		g.swingAt(.15)
		kind := 0
		if sel.ID == itWand1 {
			kind = 2
		}
		g.shoot(cx, cy, in.ax, in.ay, 18, Shot{R: .3, Dmg: it.Pow, Kind: kind, Friendly: true, Col: it.Col, Life: 1.2})
	case kBomb:
		if g.useCd > 0 {
			return
		}
		g.useCd = .5
		g.take(sel.ID, 1)
		g.meta.Bombs++
		g.shoot(cx, cy, in.ax, in.ay-1, 13, Shot{R: .3, Dmg: it.Pow * float64(1+b2i(g.is("Bomber"))), Kind: 1, Friendly: true, Grav: 25, Col: it.Col, Life: 2})
	case kHeal:
		if g.useCd > 0 || g.hp >= g.maxHP {
			return
		}
		g.useCd = 1
		g.take(sel.ID, 1)
		g.meta.Salves++
		g.sound("heal")
		heal := it.Pow * float64(1+b2i(g.is("Alchemist")))
		g.hp = math.Min(g.maxHP, g.hp+heal)
		g.popText(cx, cy-1, fmt.Sprintf("+%d", int(heal)), rgb(0x60ff90))
	case kFood:
		if g.useCd > 0 || g.food >= 99 {
			return
		}
		g.useCd = .6
		g.sound("eat")
		g.take(sel.ID, 1)
		g.food = math.Min(100, g.food+it.Pow)
		if sel.ID == itRoast {
			g.hp = math.Min(g.maxHP, g.hp+15)
		}
		g.popText(cx, cy-1, "Yum", rgb(0xffc070))
	case kArmor:
		if g.useCd > 0 {
			return
		}
		g.useCd = .5
		g.inv[g.sel].ID, g.armor = g.armor, sel.ID
		if g.inv[g.sel].ID == 0 {
			g.inv[g.sel].N = 0
		}
	}
}

// gather hits the tree, rock or ore deposit under the aim with a pick of strength pow.
func (g *Game) gather(pow, reach float64) {
	in, l := &g.in, g.lv
	cx, _ := center(&g.pl)
	g.swingAt(.25)
	for i := range l.nodes {
		nd := &l.nodes[i]
		top := nd.Y - 1.4
		if nd.K == nTree {
			top = nd.Y - 6
		}
		if nd.K >= nChest || math.Abs(in.ax-nd.X) > 1 || in.ay < top || in.ay > nd.Y+.3 || math.Abs(nd.X-cx) > reach || g.useCd > 0 {
			continue
		}
		g.useCd = .3
		if nd.K == nOre && nd.Ore-itCopper > int(pow) {
			g.popText(nd.X, nd.Y-1.5, "Needs a better pick", rgb(0xffa0a0))
			return
		}
		nd.HP -= (1 + pow*.5) * g.mineMul
		nd.Shake = .15
		g.sound(map[bool]string{true: "chop", false: "rock"}[nd.K == nTree])
		g.burst(nd.X, in.ay, 7, nodeCol(nd), 4)
		if nd.HP <= 0 {
			switch nd.K {
			case nTree:
				g.dropItem(nd.X, nd.Y-2, itWood, 2+rand.Intn(2))
				g.dropItem(nd.X, nd.Y-3, itFiber, 1)
				if rand.Intn(2) == 0 {
					g.dropItem(nd.X, nd.Y-4, itBerry, 1+rand.Intn(3))
				}
			case nRock:
				g.dropItem(nd.X, nd.Y-1, itStone, 1+rand.Intn(2))
			case nOre:
				g.dropItem(nd.X, nd.Y-1, nd.Ore, 1+rand.Intn(2))
				g.dropItem(nd.X, nd.Y-1, itStone, 1)
			}
			l.nodes = append(l.nodes[:i], l.nodes[i+1:]...)
			g.meta.Mined++
			g.sound("break")
		}
		return
	}
}

// strike swings at the creatures in front within r tiles; it says whether it hit any.
func (g *Game) strike(pow, r, cd float64) bool {
	if g.useCd > 0 {
		return false
	}
	in := &g.in
	cx, cy := center(&g.pl)
	g.swingDir = math.Atan2(in.ay-cy, in.ax-cx)
	hit := false
	for i := range g.ents {
		e := &g.ents[i]
		ex, ey := center(&e.Body)
		a := math.Atan2(ey-cy, ex-cx) - g.swingDir
		a = math.Atan2(math.Sin(a), math.Cos(a))
		if math.Hypot(ex-cx, ey-cy) < r+e.W/2 && math.Abs(a) < 1.3 {
			g.hurtEnt(e, pow, cx)
			hit = true
		}
	}
	if hit || r > 2 {
		g.useCd = cd
		g.swingAt(.3)
	}
	return hit
}

func (g *Game) swingAt(t float64) {
	if g.swing <= 0 {
		g.swing, g.swingLen = t, t
		g.sound("swing")
		g.swingDir = math.Atan2(g.in.ay-(g.pl.Y+g.pl.H/2), g.in.ax-(g.pl.X+g.pl.W/2))
	}
}

func (g *Game) magnet() float64 {
	if g.hasPet("Fox") {
		return 9
	}
	return 4.5
}

// dust kicks up a puff at the player's feet.
func (g *Game) dust(n int) {
	c := biomes[g.lv.biome].Soil
	for i := 0; i < n; i++ {
		g.parts = append(g.parts, Part{g.pl.X + g.pl.W/2, g.pl.Y + g.pl.H - .1, (rand.Float64() - .5) * 3, -rand.Float64() * 2, 0, .35, .09, 4, shade(c, 1.2), ""})
	}
}
