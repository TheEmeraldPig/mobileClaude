package game

import (
	"math"
	"math/rand"
)

// The land is a smooth height curve (natural slopes and cliffs, nothing can be dug), plus floating
// rock ledges you can jump onto from below. Things to gather (trees, rocks, ore) stand on it.

const res = 4 // height samples per world unit

// Resource nodes
const (
	nTree = iota
	nRock
	nOre
	nChest
	nCave    // a hidden cave mouth
	nStation // a camp station; Ore is which one
	nFire    // the camp fire
)

// Level kinds
const (
	lkOpen = iota
	lkCave
	lkCamp
)

type Node struct {
	X, Y    float64 // base, on the ground
	K, Ore  int     // kind; ore item for nOre
	HP, Max float64
}

type Ledge struct{ X0, X1, Y float64 }

var biomeNames = []string{"Verdant Reach", "Glowcap Hollow", "Ember Dunes"}

type Level struct {
	W, kind      int
	hs, ceil     []float64 // ground (y grows downward) and, in caves, ceiling height every 1/res units
	ledges       []Ledge
	nodes        []Node
	biome, idx   int
	boss         bool
	exitX, exitY float64
	portal       bool
}

// ground is the land's height at x, smoothly interpolated.
func (l *Level) ground(x float64) float64 {
	f := math.Max(0, math.Min(float64(len(l.hs)-2), x*res))
	i := int(f)
	return l.hs[i] + (l.hs[i+1]-l.hs[i])*(f-float64(i))
}

// top is the cave ceiling's height at x (far above if there is none).
func (l *Level) top(x float64) float64 {
	if l.ceil == nil {
		return -1e9
	}
	f := math.Max(0, math.Min(float64(len(l.ceil)-2), x*res))
	i := int(f)
	return l.ceil[i] + (l.ceil[i+1]-l.ceil[i])*(f-float64(i))
}

// Deterministic value noise.
func hash(x, y, s int) float64 {
	h := uint32(x*374761393 + y*668265263 + s*1442695041)
	h = (h ^ (h >> 13)) * 1274126177
	h ^= h >> 16
	return float64(h&0xffffff) / 0xffffff
}

func noise(x, y float64, s int) float64 {
	xi, yi := math.Floor(x), math.Floor(y)
	fx, fy := x-xi, y-yi
	fx, fy = fx*fx*(3-2*fx), fy*fy*(3-2*fy)
	ix, iy := int(xi), int(yi)
	a := hash(ix, iy, s) + (hash(ix+1, iy, s)-hash(ix, iy, s))*fx
	b := hash(ix, iy+1, s) + (hash(ix+1, iy+1, s)-hash(ix, iy+1, s))*fx
	return a + (b-a)*fy
}

func fbm(x, y float64, s int) float64 {
	return (noise(x, y, s)*4 + noise(x*2, y*2, s+1)*2 + noise(x*4, y*4, s+2)) / 7
}

var oreByBiome = [3][2]int{{itCopper, itIron}, {itIron, itCrystal}, {itCrystal, itEmber}}

func genLevel(seed, idx int) *Level {
	r := rand.New(rand.NewSource(int64(seed*97 + idx)))
	s := seed*13 + idx*7
	l := &Level{W: 230, biome: idx / 3, idx: idx, boss: idx%3 == 2}
	if l.boss {
		l.W = 70
	}
	n := l.W*res + 2
	l.hs = make([]float64, n)
	for i := range l.hs {
		x := float64(i) / res
		h := 30 + (fbm(x*.02, 0, s)-.5)*34 + (noise(x*.09, 3, s)-.5)*5
		// soft terraces give flat shelves joined by steep natural slopes
		t := 4 + 3*noise(x*.05, 9, s)
		h += (math.Round(h/t)*t - h) * .7
		if l.boss {
			h = 32 + math.Sin(x*.15)*.8
		}
		for _, c := range []float64{6, float64(l.W - 7)} { // flat ground at start and exit
			if d := math.Abs(x - c); d < 10 {
				k := math.Max(0, d-4) / 6
				h = 30*(1-k) + h*k
			}
		}
		l.hs[i] = h
	}
	l.clampSlopes()
	// floating ledges
	for x := 16.0; x < float64(l.W)-14; x += 9 + r.Float64()*14 {
		w := 4 + r.Float64()*5
		y := l.ground(x)
		for t := x; t <= x+w; t += .25 {
			y = math.Min(y, l.ground(t))
		}
		y -= 4 + r.Float64()*2
		if l.boss {
			y = 27 - r.Float64()*3
		}
		l.ledges = append(l.ledges, Ledge{x, x + w, y})
		if !l.boss && r.Intn(3) == 0 {
			l.nodes = append(l.nodes, Node{X: x + w/2, Y: y, K: nChest, HP: 1, Max: 1})
		}
	}
	if !l.boss {
		ores := oreByBiome[l.biome]
		for x := 16.0; x < float64(l.W)-14; x += 3 + r.Float64()*6 {
			if math.Abs(l.ground(x-.6)-l.ground(x+.6)) > .9 { // too steep to stand on
				continue
			}
			nd := Node{X: x, Y: l.ground(x)}
			switch k := r.Float64(); {
			case k < .45:
				nd.K, nd.HP = nTree, 4
			case k < .7:
				nd.K, nd.HP = nRock, 4
			default:
				nd.K, nd.Ore, nd.HP = nOre, ores[0], 6
				if r.Float64() < .35+.1*float64(idx%3) {
					nd.Ore, nd.HP = ores[1], 9
				}
			}
			nd.Max = nd.HP
			l.nodes = append(l.nodes, nd)
		}
		for i := 0; i < 1+r.Intn(2); i++ { // hidden caves, on flat ground
			for t := 0; t < 20; t++ {
				x := 30 + r.Float64()*float64(l.W-50)
				if math.Abs(l.ground(x-1)-l.ground(x+1)) < .6 {
					l.nodes = append(l.nodes, Node{X: x, Y: l.ground(x), K: nCave})
					break
				}
			}
		}
	}
	l.exitX = float64(l.W) - 7
	l.exitY = l.ground(l.exitX)
	l.portal = !l.boss
	return l
}

// clampSlopes keeps every cliff jumpable: at most 2.2 units of rise per unit of distance.
func (l *Level) clampSlopes() {
	n := len(l.hs)
	for pass := 0; pass < 2; pass++ {
		for i := 1; i < n; i++ {
			l.hs[i] = math.Max(l.hs[i], l.hs[i-1]-2.2/res)
		}
		for i := n - 2; i >= 0; i-- {
			l.hs[i] = math.Max(l.hs[i], l.hs[i+1]-2.2/res)
		}
	}
}

// genCave makes a hidden cave below level idx: a winding tunnel with ore, chests and a way out.
func genCave(seed, idx int) *Level {
	r := rand.New(rand.NewSource(int64(seed*31 + idx)))
	s := seed*17 + idx
	l := &Level{W: 70, kind: lkCave, biome: idx / 3, idx: idx}
	n := l.W*res + 2
	l.hs, l.ceil = make([]float64, n), make([]float64, n)
	for i := range l.hs {
		x := float64(i) / res
		l.hs[i] = 34 + (fbm(x*.05, 1, s)-.5)*14
		l.ceil[i] = l.hs[i] - 6 - fbm(x*.08, 4, s)*5
	}
	l.clampSlopes()
	for i := range l.ceil {
		l.ceil[i] = math.Min(l.ceil[i], l.hs[i]-5.5)
	}
	ores := oreByBiome[l.biome]
	for x := 10.0; x < float64(l.W)-8; x += 3 + r.Float64()*5 {
		nd := Node{X: x, Y: l.ground(x), K: nOre, Ore: ores[r.Intn(2)], HP: 7, Max: 7}
		if r.Intn(4) == 0 {
			nd.K, nd.Ore = nChest, 0
		}
		l.nodes = append(l.nodes, nd)
	}
	l.exitX, l.portal = float64(l.W)-5, true
	l.exitY = l.ground(l.exitX)
	return l
}

// genCamp makes the camp between runs: a clearing with a fire, two stations and the way out.
func genCamp() *Level {
	l := &Level{W: 64, kind: lkCamp, biome: 3}
	l.hs = make([]float64, l.W*res+2)
	for i := range l.hs {
		x := float64(i) / res
		l.hs[i] = 30 + math.Sin(x*.12)*.6 + math.Max(0, 8-x)*.8
	}
	for _, x := range []float64{6, 11, 44, 52, 58} {
		l.nodes = append(l.nodes, Node{X: x, Y: l.ground(x), K: nTree})
	}
	l.nodes = append(l.nodes, Node{X: 18, Y: l.ground(18), K: nStation, Ore: 0}, Node{X: 26, Y: l.ground(26), K: nFire},
		Node{X: 34, Y: l.ground(34), K: nStation, Ore: 1})
	l.exitX, l.portal = float64(l.W)-8, true
	l.exitY = l.ground(l.exitX)
	return l
}

// Physics bodies use world units; X,Y is the top-left corner.
type Body struct {
	X, Y, W, H, VX, VY float64
	Ground, Wall       bool
}

// move walks a body along the land: it climbs slopes up to about 60 degrees, steeper ones
// block it (jump them), it sticks to slopes going down, and lands on ledges from above.
func (l *Level) move(b *Body, dt float64) {
	b.Wall = false
	feet := b.Y + b.H
	nx := math.Max(1, math.Min(float64(l.W-1)-b.W, b.X+b.VX*dt))
	if g := l.ground(nx + b.W/2); feet > g+.02 {
		if !b.Ground || feet-g > math.Abs(nx-b.X)*1.8+.02 {
			nx, b.VX, b.Wall = b.X, 0, true
		}
	}
	b.X = nx
	was := b.Ground
	b.Ground = false
	b.Y += b.VY * dt
	cx, nf := b.X+b.W/2, b.Y+b.H
	if g := l.ground(cx); nf >= g || (was && b.VY >= 0 && nf > g-.45) {
		b.Y, b.Ground = g-b.H, true
		b.VY = math.Min(b.VY, 0)
	}
	for _, le := range l.ledges {
		if cx > le.X0 && cx < le.X1 && b.VY >= 0 && feet <= le.Y+.05 && b.Y+b.H >= le.Y {
			b.Y, b.VY, b.Ground = le.Y-b.H, 0, true
		}
	}
	if c := l.top(cx); b.Y < c {
		b.Y, b.VY = c, math.Max(b.VY, 0)
	}
	b.Y = math.Max(-30, b.Y)
}
