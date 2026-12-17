package game

import (
	"math"
	"math/rand"
)

// Tiles
const (
	Air = iota
	Dirt
	Grass
	Stone
	Copper
	Iron
	Crystal
	Ember
	Sand
	Plank
	Torch
	Chest
	Bedrock
	NTiles
)

var (
	tileHard = [NTiles]float64{0, .35, .35, .8, 1.1, 1.5, 2, 2.4, .3, .5, .05, 0, 1e9}
	tileTier = [NTiles]int{0, 0, 0, 0, 0, 1, 2, 3, 0, 0, 0, 0, 99}
	tileDrop = [NTiles]int{0, itDirt, itDirt, itStone, itCopper, itIron, itCrystal, itEmber, itSand, itWood, itTorch, 0, 0}
)

func solid(t uint8) bool { return t != Air && t != Torch && t != Chest }

// Each run is 3 biomes of 3 levels: two open-sky levels, then a boss arena.
var biomeNames = []string{"Verdant Reach", "Glowcap Hollow", "Ember Dunes"}

type Tree struct {
	X, Y float64 // base of the trunk
	H    float64
	HP   float64
}

type Level struct {
	W, H         int
	t            []uint8
	wall         []bool
	surf         []int
	biome, idx   int
	boss         bool
	trees        []Tree
	exitX, exitY float64
	portal       bool
}

func (l *Level) at(x, y int) uint8 {
	if x < 0 || x >= l.W || y >= l.H {
		return Bedrock
	}
	if y < 0 {
		return Air
	}
	return l.t[y*l.W+x]
}

func (l *Level) set(x, y int, v uint8) {
	if x > 0 && x < l.W-1 && y >= 0 && y < l.H-1 {
		l.t[y*l.W+x] = v
	}
}

func (l *Level) wallAt(x, y int) bool {
	return x >= 0 && x < l.W && y >= 0 && y < l.H && l.wall[y*l.W+x]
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

func genLevel(seed, idx int) *Level {
	r := rand.New(rand.NewSource(int64(seed*97 + idx)))
	s := seed*13 + idx*7
	l := &Level{W: 230, H: 90, biome: idx / 3, idx: idx, boss: idx%3 == 2}
	if l.boss {
		l.W = 76
	}
	l.t = make([]uint8, l.W*l.H)
	l.wall = make([]bool, l.W*l.H)
	l.surf = make([]int, l.W)
	top, soil := uint8(Grass), uint8(Dirt)
	if l.biome == 2 {
		top, soil = Sand, Sand
	}
	ores := [3][2]uint8{{Copper, Iron}, {Iron, Crystal}, {Crystal, Ember}}[l.biome]
	for x := 0; x < l.W; x++ {
		h := 34 + (fbm(float64(x)*.025, 0, s)-.5)*30 + (noise(float64(x)*.1, 3, s)-.5)*5
		if l.boss {
			h = 36 + (noise(float64(x)*.08, 0, s)-.5)*2
		}
		// flat ground at the start and the exit
		for _, c := range []float64{6, float64(l.W - 7)} {
			if d := math.Abs(float64(x) - c); d < 10 {
				k := math.Max(0, d-4) / 6
				h = 34*(1-k) + h*k
			}
		}
		l.surf[x] = int(h)
		for y := l.surf[x]; y < l.H; y++ {
			d := y - l.surf[x]
			t := uint8(Stone)
			if d == 0 {
				t = top
			} else if float64(d) < 4+noise(float64(x)*.2, float64(y)*.2, s+5)*5 {
				t = soil
			}
			if !l.boss && d > 3 && x > 14 && x < l.W-14 {
				worm := math.Abs(fbm(float64(x)*.05, float64(y)*.09, s+7) - .5)
				if worm < .03+float64(d)*.0007 || fbm(float64(x)*.035, float64(y)*.05, s+3) > .66 {
					t = Air
				}
			}
			if t == Stone && noise(float64(x)*.3, float64(y)*.3, s+11) > .76 {
				t = ores[0]
				if d > 22 && hash(x/3, y/3, s) > .45 {
					t = ores[1]
				}
			}
			if x == 0 || x == l.W-1 || y == l.H-1 {
				t = Bedrock
			}
			l.t[y*l.W+x] = t
			l.wall[y*l.W+x] = d > 1
		}
	}
	if l.boss { // floating platforms
		for i := 0; i < 4; i++ {
			px, py := 14+i*14+r.Intn(5), 27-r.Intn(5)
			for k := 0; k < 6; k++ {
				l.set(px+k, py, Plank)
			}
		}
	} else {
		for x := 18; x < l.W-18; x += 5 + r.Intn(9) {
			if y := l.surf[x]; l.at(x-1, y-1) == Air && l.at(x+1, y-1) == Air && l.at(x, y) != Air {
				l.trees = append(l.trees, Tree{float64(x) + .5, float64(y), 5 + r.Float64()*4, 3})
			}
		}
		for n := 0; n < 40; n++ { // treasure chests in caves
			x, y := 20+r.Intn(l.W-40), 45+r.Intn(l.H-50)
			if l.at(x, y) == Air && solid(l.at(x, y+1)) {
				l.t[y*l.W+x] = Chest
			}
		}
	}
	l.exitX, l.exitY = float64(l.W-7)+.5, float64(l.surf[l.W-7])
	l.portal = !l.boss
	return l
}

// Physics bodies use tile units; X,Y is the top-left corner.
type Body struct {
	X, Y, W, H, VX, VY float64
	Ground, Wall       bool
}

func (l *Level) hit(x, y, w, h float64) bool {
	for ty := int(math.Floor(y)); ty <= int(math.Floor(y+h-1e-4)); ty++ {
		for tx := int(math.Floor(x)); tx <= int(math.Floor(x+w-1e-4)); tx++ {
			if solid(l.at(tx, ty)) {
				return true
			}
		}
	}
	return false
}

func (l *Level) move(b *Body, dt float64, step bool) {
	b.Wall = false
	if nx := b.X + b.VX*dt; l.hit(nx, b.Y, b.W, b.H) {
		if step && b.Ground && !l.hit(nx, b.Y-1.02, b.W, b.H) {
			b.X, b.Y = nx, b.Y-1.02
		} else {
			if b.VX > 0 {
				b.X = math.Floor(nx+b.W) - b.W - 1e-3
			} else if b.VX < 0 {
				b.X = math.Floor(nx) + 1 + 1e-3
			}
			b.VX, b.Wall = 0, true
		}
	} else {
		b.X = nx
	}
	b.Ground = false
	if ny := b.Y + b.VY*dt; l.hit(b.X, ny, b.W, b.H) {
		if b.VY > 0 {
			b.Y, b.Ground = math.Floor(ny+b.H)-b.H-1e-3, true
		} else {
			b.Y = math.Floor(ny) + 1 + 1e-3
		}
		b.VY = 0
	} else {
		b.Y = ny
	}
	b.X = math.Max(1, math.Min(float64(l.W-1)-b.W, b.X))
	b.Y = math.Max(-30, b.Y)
}

// Light, 0..1 per tile, for a region. Sky light pours straight down to the first solid tile,
// glowing tiles and lights add more, then two sweeps spread it with falloff.
func (g *Game) computeLight(x0, y0, w, h int) []float32 {
	l := g.lv
	L := make([]float32, w*h)
	sky := float32([]float64{1, .8, .95}[l.biome])
	for x := 0; x < w; x++ {
		wx, open := x0+x, true
		for y := -1; y < y0+h; y++ {
			t := l.at(wx, y)
			if solid(t) {
				open = false
			}
			if y < y0 {
				continue
			}
			i := (y-y0)*w + x
			if open {
				L[i] = sky
			} else if !l.wallAt(wx, y) && !solid(t) {
				L[i] = sky * .75
			}
			switch t {
			case Crystal, Ember:
				L[i] = max(L[i], .75)
			case Torch:
				L[i] = 1
			case Chest:
				L[i] = max(L[i], .5)
			}
		}
	}
	for _, p := range g.lights {
		cx, cy := int(p[0])-x0, int(p[1])-y0
		rad := int(p[2]) + 1
		for y := cy - rad; y <= cy+rad; y++ {
			for x := cx - rad; x <= cx+rad; x++ {
				if x >= 0 && y >= 0 && x < w && y < h {
					d := math.Hypot(float64(x-cx), float64(y-cy))
					L[y*w+x] = max(L[y*w+x], float32(1-d/p[2]))
				}
			}
		}
	}
	fall := func(x, y int) float32 {
		if solid(l.at(x0+x, y0+y)) {
			return .2
		}
		return .07
	}
	for pass := 0; pass < 2; pass++ {
		for y := 0; y < h; y++ {
			for x := 0; x < w; x++ {
				i, f := y*w+x, fall(x, y)
				if x > 0 {
					L[i] = max(L[i], L[i-1]-f)
				}
				if y > 0 {
					L[i] = max(L[i], L[i-w]-f)
				}
			}
		}
		for y := h - 1; y >= 0; y-- {
			for x := w - 1; x >= 0; x-- {
				i, f := y*w+x, fall(x, y)
				if x < w-1 {
					L[i] = max(L[i], L[i+1]-f)
				}
				if y < h-1 {
					L[i] = max(L[i], L[i+w]-f)
				}
			}
		}
	}
	return L
}
