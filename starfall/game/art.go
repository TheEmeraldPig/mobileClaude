package game

import (
	_ "embed"
	"fmt"
	"image"
	"image/color"
	"math"
	"math/rand"
	"strings"

	"github.com/hajimehoshi/ebiten/v2"
)

// Hand-drawn sprites (assets/sprites.txt) and generated natural pixel art: trees, rocks, clouds,
// background hills and the ground, all made once per level.

//go:embed assets/sprites.txt
var spriteSrc string

var palette = map[byte]color.RGBA{
	'o': rgb(0x1c1626), 'h': rgb(0x5a3a24), 'H': rgb(0x7c5434), 's': rgb(0xf2c296), 'S': rgb(0xc88a62),
	'r': rgb(0xd8483c), 'R': rgb(0x962a2c), 't': rgb(0x3e8c6c), 'T': rgb(0x2a624c), 'b': rgb(0x6c4428),
	'y': rgb(0xf2c84a), 'p': rgb(0x4c4e68), 'P': rgb(0x34344a), 'k': rgb(0x5c3a24), 'K': rgb(0x3e2618),
	'w': rgb(0xffffff), 'W': rgb(0xd8d0c8), 'n': rgb(0x9a6a3c), 'N': rgb(0x5e3c22), 'g': rgb(0x90ffe0),
	'f': rgb(0xffd040), 'F': rgb(0xff8030), 'G': rgb(0x4a8a3a),
}

var sheet = func() map[string][]string {
	m, cur := map[string][]string{}, ""
	for _, l := range strings.Split(spriteSrc, "\n") {
		l = strings.TrimRight(l, "\r ")
		switch {
		case strings.HasPrefix(l, "#"):
		case strings.HasPrefix(l, "@"):
			cur = l[1:]
		case cur != "" && l != "":
			m[cur] = append(m[cur], l)
		}
	}
	return m
}()

var spriteCache = map[string]*ebiten.Image{}

// spr returns a sprite with its a/c/d/x letters taken from colour c; swap recolours other letters.
func spr(name string, c color.RGBA, swap ...map[byte]color.RGBA) *ebiten.Image {
	key := fmt.Sprint(name, c, swap)
	if im := spriteCache[key]; im != nil {
		return im
	}
	rows := sheet[name]
	w := 0
	for _, r := range rows {
		w = max(w, len(r))
	}
	im := image.NewRGBA(image.Rect(0, 0, w, len(rows)))
	tint := map[byte]color.RGBA{'a': shade(c, 1.35), 'c': c, 'd': shade(c, .68), 'x': shade(c, .28)}
	for y, r := range rows {
		for x := 0; x < len(r); x++ {
			if col, ok := tint[r[x]]; ok {
				im.SetRGBA(x, y, col)
			} else if col, ok := lookup(swap, r[x]); ok {
				im.SetRGBA(x, y, col)
			} else if col, ok := palette[r[x]]; ok {
				im.SetRGBA(x, y, col)
			}
		}
	}
	spriteCache[key] = ebiten.NewImageFromImage(im)
	return spriteCache[key]
}

func lookup(ms []map[byte]color.RGBA, k byte) (color.RGBA, bool) {
	for _, m := range ms {
		if c, ok := m[k]; ok {
			return c, true
		}
	}
	return color.RGBA{}, false
}

// blit draws a sprite with its bottom centre at (x, y), scaled by a whole number, mirrored if flip.
func blit(dst, im *ebiten.Image, x, y float64, sc int, flip bool, bright float32) {
	b := im.Bounds()
	op := &ebiten.DrawImageOptions{}
	op.GeoM.Translate(-float64(b.Dx())/2, -float64(b.Dy()))
	if flip {
		op.GeoM.Scale(-1, 1)
	}
	op.GeoM.Scale(float64(sc), float64(sc))
	op.GeoM.Translate(math.Round(x), math.Round(y))
	op.ColorScale.Scale(bright, bright, bright, 1)
	dst.DrawImage(im, op)
}

// canvas paints generated pixel art.
type canvas struct{ *image.RGBA }

func newCanvas(w, h int) canvas { return canvas{image.NewRGBA(image.Rect(0, 0, w, h))} }

func (cv canvas) img() *ebiten.Image { return ebiten.NewImageFromImage(cv.RGBA) }

func ell(cx, cy, rx, ry float64) func(x, y float64) float64 {
	return func(x, y float64) float64 { return 1 - (x-cx)*(x-cx)/(rx*rx) - (y-cy)*(y-cy)/(ry*ry) }
}

// blob paints a natural shape: where in(x,y) plus a little noise is above zero. It is lit from the
// top left, textured in clumps, and gets a dark outline where it meets empty pixels.
func (cv canvas) blob(x0, y0, x1, y1, seed int, in func(x, y float64) float64, base color.RGBA, outline bool) {
	m := func(x, y int) bool {
		fx, fy := float64(x), float64(y)
		return in(fx, fy)+(noise(fx/3, fy/3, seed)-.5)*.45 > 0
	}
	for y := y0; y < y1; y++ {
		for x := x0; x < x1; x++ {
			if !image.Pt(x, y).In(cv.Rect) {
				continue
			}
			if !m(x, y) {
				if outline && cv.RGBAAt(x, y).A == 0 && (m(x-1, y) || m(x+1, y) || m(x, y-1) || m(x, y+1)) {
					cv.SetRGBA(x, y, shade(base, .3))
				}
				continue
			}
			k := []float64{.86, .94, 1, 1.06}[min(3, int(noise(float64(x)/2.5, float64(y)/2.5, seed+5)*4))]
			switch {
			case !m(x-1, y-1) || !m(x, y-1):
				k = 1.3
			case !m(x+1, y+1) || !m(x, y+1):
				k = .68
			case !m(x-2, y-2):
				k = 1.14
			case !m(x+2, y+2):
				k = .8
			}
			cv.SetRGBA(x, y, shade(base, k))
		}
	}
}

// makeTree draws one tree, mushroom or cactus; its base is the bottom centre of the image.
func makeTree(biome, v int) *ebiten.Image {
	const w, h = 72, 120
	cv := newCanvas(w, h)
	r := rand.New(rand.NewSource(int64(biome*10 + v)))
	cx := float64(w / 2)
	ht := 46 + float64(v)*10 + r.Float64()*8 // trunk height
	switch biome {
	case 0, 1:
		bark, bw := rgb(0x6a4630), 3.5
		if biome == 1 {
			bark, bw = rgb(0xd0c0e0), 4
		}
		lean := (r.Float64() - .5) * 8
		for y := 0; y < int(ht); y++ {
			t := float64(y) / ht
			hw := bw*(1-t*.4) + math.Max(0, 3-float64(y))*1.5 // flared roots
			mid := cx + lean*t*t
			for x := int(mid - hw); x <= int(mid+hw); x++ {
				k := 1.0
				switch {
				case x == int(mid-hw):
					k = .4
				case x == int(mid+hw):
					k = .3
				case x == int(mid-hw)+1:
					k = 1.2
				case x >= int(mid+hw)-1:
					k = .75
				case hash(x, y/3, 5) > .8:
					k = .82
				}
				cv.SetRGBA(x, h-1-y, shade(bark, k))
			}
		}
		top := float64(h) - ht
		if biome == 0 {
			for i := 0; i < 7; i++ {
				bx, by := cx+lean+(r.Float64()-.5)*34, top-4+(r.Float64()-.4)*20
				rx, ry := 11+r.Float64()*7, 9+r.Float64()*5
				c := []color.RGBA{rgb(0x2e7038), rgb(0x3c8c42), rgb(0x4ea64a)}[min(2, i/2)]
				cv.blob(int(bx-rx-3), int(by-ry-3), int(bx+rx+3), int(by+ry+3), v*9+i, ell(bx, by, rx, ry), c, true)
			}
		} else {
			cy := top + 2
			rx := 22 + float64(v)*3
			cap := func(x, y float64) float64 {
				if y > cy+4 {
					return -1
				}
				return ell(cx+lean, cy+4, rx, 13)(x, y)
			}
			cv.blob(0, int(cy-12), w, int(cy+6), v*7, cap, rgb(0x8452d4), true)
			for i := 0; i < 6; i++ { // glowing spots
				sx, sy := cx+lean+(r.Float64()-.5)*rx*1.4, cy-2-r.Float64()*7
				cv.blob(int(sx-3), int(sy-3), int(sx+4), int(sy+4), i+40, ell(sx, sy, 1.8, 1.4), palette['g'], false)
			}
		}
	case 2: // cactus with arms
		c := rgb(0x5a9a5a)
		box := func(x0, y0, x1, y1 float64) func(x, y float64) float64 {
			return func(x, y float64) float64 {
				return math.Min(math.Min(x-x0, x1-x), math.Min(y-y0, y1-y)) / 3
			}
		}
		top := float64(h) - ht*.8
		parts := []func(x, y float64) float64{box(cx-5, top, cx+5, h+4)}
		for _, s := range []float64{-1, 1} {
			ay := top + 14 + r.Float64()*20
			ax := cx + s*13
			parts = append(parts, box(math.Min(ax, cx)-3, ay, math.Max(ax, cx)+3, ay+6), box(ax-4, ay-18-r.Float64()*8, ax+4, ay+6))
		}
		in := func(x, y float64) float64 {
			v := -1.0
			for _, p := range parts {
				v = math.Max(v, p(x, y))
			}
			return v
		}
		cv.blob(0, 0, w, h, v, in, c, true)
		for y := 0; y < h; y++ { // ribs
			for x := 0; x < w; x++ {
				if p := cv.RGBAAt(x, y); p.A != 0 && p.G > 100 && x%3 == 0 {
					cv.SetRGBA(x, y, shade(p, .85))
				}
			}
		}
		cv.blob(int(cx-4), int(top-4), int(cx+4), int(top+3), 9, ell(cx, top, 2.5, 2), rgb(0xff6a8a), true)
	}
	return cv.img()
}

// makeRock draws a boulder, studded with ore if ore is not zero.
func makeRock(stone color.RGBA, ore, v int) *ebiten.Image {
	cv := newCanvas(36, 26)
	cv.blob(0, 0, 36, 26, v, ell(18, 16, 15, 10), shade(stone, .85), true)
	cv.blob(0, 0, 36, 26, v+3, ell(13, 13, 9, 7), stone, false)
	if ore != 0 {
		c := items[ore].Col
		for i := 0; i < 5; i++ {
			gx, gy := 8+hash(i, v, 1)*20, 9+hash(i, v, 2)*10
			cv.blob(int(gx-4), int(gy-4), int(gx+4), int(gy+4), i+v*5, ell(gx, gy, 2.2, 1.8), c, true)
		}
	}
	return cv.img()
}

func makeCloud(v int) *ebiten.Image {
	cv := newCanvas(80, 30)
	r := rand.New(rand.NewSource(int64(v)))
	var parts []func(x, y float64) float64
	for i := 0; i < 5; i++ {
		x := 14 + float64(i)*13 + r.Float64()*4
		ry := 6 + r.Float64()*6 - math.Abs(float64(i)-2)*1.5
		parts = append(parts, ell(x, 22-ry*.6, 9+r.Float64()*4, ry))
	}
	in := func(x, y float64) float64 {
		if y > 23 {
			return -1
		}
		v := -1.0
		for _, p := range parts {
			v = math.Max(v, p(x, y))
		}
		return v
	}
	cv.blob(0, 0, 80, 30, v, in, rgb(0xf4f6ff), false)
	return cv.img()
}

// makeHills draws one background layer that repeats sideways: a rough ridge with trees, mushrooms
// or mesas and cacti standing along it.
func makeHills(biome, layer int, c color.RGBA) *ebiten.Image {
	const w, h = 640, 190
	cv := newCanvas(w, h)
	r := rand.New(rand.NewSource(int64(biome*10 + layer)))
	ph := [3]float64{r.Float64() * 6, r.Float64() * 6, r.Float64() * 6}
	ridge := func(x float64) float64 {
		u := x / w * 2 * math.Pi
		if biome == 2 && layer == 0 {
			return 70 + math.Max(-18, math.Min(18, math.Sin(u*3+ph[0])*60))
		}
		a := []float64{30, 20, 13}[layer]
		return 80 + a*math.Sin(u*2+ph[0]) + a*.5*math.Sin(u*5+ph[1]) + a*.25*math.Sin(u*11+ph[2])
	}
	for x := 0; x < w; x++ {
		top := int(ridge(float64(x)) + (noise(float64(x)/3, 0, layer)-.5)*2)
		for y := max(0, top); y < h; y++ {
			k := []float64{.94, 1, 1.04}[min(2, int(noise(float64(x)/14, float64(y)/7, layer+20)*3))]
			if y == top {
				k = 1.15
			}
			cv.SetRGBA(x, y, shade(c, k))
		}
	}
	for n := 0; n < 22+layer*8; n++ {
		x := r.Float64() * w
		s := 5 + r.Float64()*5 + float64(layer)*3
		for _, xx := range []float64{x, x - w, x + w} {
			y := ridge(x) + 3
			x0, x1 := int(xx-s*2), int(xx+s*2)
			switch biome {
			case 0:
				cv.blob(x0, int(y-s*3.5), x1, int(y), n, func(px, py float64) float64 {
					return math.Max(ell(xx, y-s*1.9, s, s*1.1)(px, py), ell(xx, y-s*.5, s*.25, s)(px, py))
				}, shade(c, .92), false)
			case 1:
				cv.blob(x0, int(y-s*3), x1, int(y), n, func(px, py float64) float64 {
					if py > y-s*2 {
						return ell(xx, y-s, s*.3, s*1.2)(px, py)
					}
					return ell(xx, y-s*2, s*1.3, s*.7)(px, py)
				}, shade(c, 1.08), false)
			case 2:
				if layer > 0 {
					cv.blob(x0, int(y-s*2.5), x1, int(y), n, func(px, py float64) float64 {
						return math.Max(math.Min(.3-math.Abs(px-xx)/s, (py-(y-s*2.2))/s), math.Min(.2-math.Abs(px-(xx-s*.5))/s, .2-math.Abs(py-(y-s))/s))
					}, c, false)
				}
			}
		}
	}
	return cv.img()
}

// bakeGround draws the land and ledges as pixel art in strips 512 pixels wide.
func (g *Game) bakeGround() {
	l := g.lv
	b := biomes[l.biome]
	top, bot := 1e9, 0.0
	for _, v := range l.hs {
		top, bot = math.Min(top, v), math.Max(bot, v)
	}
	for _, le := range l.ledges {
		top = math.Min(top, le.Y)
	}
	for _, v := range l.ceil {
		top = math.Min(top, v-4)
	}
	top = math.Floor(top - 2)
	bot += 14
	pw, ph := l.W*artPx, int((bot-top)*artPx)
	cv := newCanvas(pw, ph)
	soil := func(x, y int, d float64) color.RGBA {
		fx, fy := float64(x), float64(y)
		if noise(fx/3.5, fy/3.5, 13) > .8 { // pebbles
			k := .95
			if noise((fx-1)/3.5, (fy-1)/3.5, 13) <= .8 {
				k = 1.15
			} else if noise((fx+1)/3.5, (fy+1)/3.5, 13) <= .8 {
				k = .7
			}
			return shade(b.Stone, k*.85)
		}
		if d > 24 && hash(x, y, 23) > .9988 { // a buried gem
			return items[oreByBiome[l.biome%3][1]].Col
		}
		c := b.Soil
		switch {
		case d < 14 && noise(fx/6, fy/5, 21) > .64 && l.biome != 2: // moss
			c = shade(b.Grass, .62)
		case noise(fx/50, fy/9, 22)+(noise(fx/6, fy/6, 24)-.5)*.3 > .74: // a band of clay or sand
			c = []color.RGBA{rgb(0xa0583a), rgb(0x6a4a7a), rgb(0xe8c890), rgb(0xa0583a)}[l.biome]
		case d > 40 && noise(fx/40, fy/6, 14) > .62: // darker layers deeper down
			c = shade(b.Soil, .8)
		}
		return shade(c, []float64{.84, .93, 1, 1.06}[min(3, int((noise(fx/5, fy/5, 11)+(hash(x, y, 12)-.5)*.2)*4))])
	}
	grass := func(d, gd float64, rock bool) color.RGBA {
		c := b.Grass
		if rock {
			c = b.Stone
		}
		switch {
		case d < 1:
			return shade(c, 1.25)
		case d >= gd-1:
			return shade(c, .7)
		}
		return c
	}
	for X := 0; X < pw; X++ {
		x := (float64(X) + .5) / artPx
		s := l.ground(x)*artPx - top*artPx
		i := min(len(l.hs)-2, max(1, int(x*res)))
		steep := math.Abs(l.hs[i+1]-l.hs[i-1])*res/2 > 1.1 || l.ceil != nil // caves have bare rock floors
		gd := 3 + float64(int(hash(X, 0, 7)*3))
		blade := 0.0
		if steep {
			gd = 2 + float64(int(hash(X, 0, 7)*2))
		} else if l.biome != 2 && hash(X, 1, 8) > .4 {
			blade = float64(int(hash(X, 2, 8) * 4))
		}
		for Y := int(s - blade); Y < ph; Y++ {
			d := float64(Y) - math.Floor(s)
			switch {
			case d < 0:
				c := shade(b.Grass, 1.1)
				if d == -blade && hash(X, 3, 9) > .93 {
					c = []color.RGBA{rgb(0xffe070), rgb(0xff80b0), rgb(0xa0e0ff)}[int(hash(X, 4, 9)*3)]
				}
				cv.SetRGBA(X, Y, c)
			case d < gd:
				cv.SetRGBA(X, Y, grass(d, gd, steep))
			default:
				cv.SetRGBA(X, Y, soil(X, Y, d))
			}
		}
	}
	for X := 0; X < pw; X++ {
		x := (float64(X) + .5) / artPx
		if c := l.top(x); l.ceil != nil { // cave ceiling, with drips of rock hanging down
			edge := (c-top)*artPx + math.Floor(hash(X, 11, 2)*hash(X/2, 12, 2)*6)
			for Y := 0; Y < int(edge) && Y < ph; Y++ {
				col := soil(X, Y, 50)
				if float64(Y) >= edge-2 {
					col = shade(b.Stone, .6)
				}
				cv.SetRGBA(X, Y, col)
			}
		}
		if hash(X, 10, 5) > .97 && l.biome != 2 { // roots reaching down from the surface
			y0 := int((l.ground(x)-top)*artPx) + 4
			for k := 0; k < 6+int(hash(X, 13, 5)*14); k++ {
				cv.SetRGBA(X+int(math.Round(math.Sin(float64(k)*.4+float64(X))*1.2)), y0+k, rgb(0x5a3a26))
			}
		}
	}
	for _, le := range l.ledges {
		for X := int(le.X0 * artPx); X < int(le.X1*artPx); X++ {
			t := (float64(X)/artPx - le.X0) / (le.X1 - le.X0)
			depth := math.Pow(math.Sin(math.Pi*t), .6)*(1.6+.3*math.Sin(le.X0+t*9))*artPx + hash(X, 5, 3)*3
			y0 := int((le.Y - top) * artPx)
			gd := 3 + float64(int(hash(X, 6, 7)*2))
			if hash(X, 7, 8) > .5 && l.biome != 2 {
				cv.SetRGBA(X, y0-1, shade(b.Grass, 1.1))
			}
			for d := 0.0; d < math.Max(gd+1, depth); d++ {
				c := grass(d, gd, false)
				if d >= gd {
					k := []float64{.8, .9, 1, 1.08}[min(3, int(noise(float64(X)/4, (float64(y0)+d)/3, 15)*4))]
					if d >= depth-2 {
						k = .55
					}
					c = shade(b.Stone, k)
				}
				cv.SetRGBA(X, y0+int(d), c)
			}
		}
	}
	g.gTop, g.gnd = top, nil
	for x := 0; x < pw; x += 512 {
		g.gnd = append(g.gnd, ebiten.NewImageFromImage(cv.SubImage(image.Rect(x, 0, min(pw, x+512), ph))))
	}
}
