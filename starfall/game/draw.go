package game

import (
	"fmt"
	"image"
	"image/color"
	"math"
	"math/rand"

	"github.com/hajimehoshi/ebiten/v2"
	"github.com/hajimehoshi/ebiten/v2/vector"
)

var whiteImg = func() *ebiten.Image {
	i := ebiten.NewImage(3, 3)
	i.Fill(color.White)
	return i.SubImage(image.Rect(1, 1, 2, 2)).(*ebiten.Image)
}()

var (
	blendAdd = ebiten.BlendLighter
	blendCut = ebiten.BlendDestinationOut
)

// hq is on while sprites are made once: shapes are anti-aliased then. Shapes drawn every frame
// use batched images instead, which is much faster on phones.
var hq bool

// pixelArt is on while the world is drawn into the low-resolution art buffer: images are then
// scaled with nearest filtering so everything stays crisp pixel art.
var pixelArt bool

const artPx = 16 // art pixels per world unit

func flt() ebiten.Filter {
	if pixelArt {
		return ebiten.FilterNearest
	}
	return ebiten.FilterLinear
}

func fillPath(dst *ebiten.Image, p *vector.Path, c color.Color, b ebiten.Blend) {
	vs, is := p.AppendVerticesAndIndicesForFilling(nil, nil)
	r, g, bl, a := c.RGBA()
	for i := range vs {
		vs[i].SrcX, vs[i].SrcY = 1.5, 1.5
		vs[i].ColorR, vs[i].ColorG, vs[i].ColorB, vs[i].ColorA = float32(r)/0xffff, float32(g)/0xffff, float32(bl)/0xffff, float32(a)/0xffff
	}
	op := &ebiten.DrawTrianglesOptions{FillRule: ebiten.FillRuleFillAll, Blend: b}
	if hq {
		op.FillRule, op.AntiAlias = ebiten.FillRuleNonZero, true
	}
	dst.DrawTriangles(vs, is, whiteImg, op)
}

// poly fills a polygon; outside sprite making it must be convex or a fan from its first point.
func poly(dst *ebiten.Image, c color.Color, pts ...float64) {
	var p vector.Path
	p.MoveTo(float32(pts[0]), float32(pts[1]))
	for i := 2; i < len(pts); i += 2 {
		p.LineTo(float32(pts[i]), float32(pts[i+1]))
	}
	p.Close()
	fillPath(dst, &p, c, ebiten.BlendSourceOver)
}

var discImg = func() *ebiten.Image {
	hq = true
	defer func() { hq = false }()
	img := ebiten.NewImage(130, 130)
	vector.DrawFilledCircle(img, 65, 65, 64, color.White, true)
	return img
}()

func img(dst, src *ebiten.Image, x, y, w, h float64, c color.Color) {
	b := src.Bounds()
	op := &ebiten.DrawImageOptions{Filter: flt()}
	op.GeoM.Scale(w/float64(b.Dx()), h/float64(b.Dy()))
	op.GeoM.Translate(x, y)
	op.ColorScale.ScaleWithColor(c)
	dst.DrawImage(src, op)
}

func circ(dst *ebiten.Image, x, y, r float64, c color.Color) {
	ellipse(dst, x, y, r, r, c)
}

func ellipse(dst *ebiten.Image, x, y, rx, ry float64, c color.Color) {
	if hq {
		vector.DrawFilledCircle(dst, float32(x), float32(y), float32(rx), c, true)
		return
	}
	img(dst, discImg, x-rx*130/128, y-ry*130/128, rx*130/64, ry*130/64, c)
}

// rrect fills a rectangle with stepped pixel corners (no rounding).
func rrect(dst *ebiten.Image, x, y, w, h, r float64, c color.Color) {
	x, y, w, h = math.Round(x), math.Round(y), math.Round(w), math.Round(h)
	k := math.Min(2, math.Min(math.Floor(r/3), math.Floor(math.Min(w, h)/4)))
	if hq || k < 1 {
		vector.DrawFilledRect(dst, float32(x), float32(y), float32(w), float32(h), c, false)
		return
	}
	for i := 0.0; i < k; i++ {
		img(dst, whiteImg, x+k-i, y+i, w-2*(k-i), 1, c)
		img(dst, whiteImg, x+k-i, y+h-1-i, w-2*(k-i), 1, c)
	}
	img(dst, whiteImg, x, y+k, w, h-2*k, c)
}

func shade(c color.RGBA, k float64) color.RGBA {
	f := func(v uint8) uint8 {
		if k > 1 {
			return uint8(math.Min(255, float64(v)+(255-float64(v))*(k-1)))
		}
		return uint8(float64(v) * k)
	}
	return color.RGBA{f(c.R), f(c.G), f(c.B), c.A}
}

func alpha(c color.RGBA, a float64) color.RGBA {
	return color.RGBA{uint8(float64(c.R) * a), uint8(float64(c.G) * a), uint8(float64(c.B) * a), uint8(float64(c.A) * a)}
}

var blendMul = ebiten.Blend{
	BlendFactorSourceRGB: ebiten.BlendFactorZero, BlendFactorSourceAlpha: ebiten.BlendFactorZero,
	BlendFactorDestinationRGB: ebiten.BlendFactorSourceColor, BlendFactorDestinationAlpha: ebiten.BlendFactorOne,
	BlendOperationRGB: ebiten.BlendOperationAdd, BlendOperationAlpha: ebiten.BlendOperationAdd,
}

// Biome look
type Biome struct {
	SkyTop, SkyLow color.RGBA
	Hills          [3]color.RGBA
	Amb            color.RGBA // light over everything; the ground darkens below it
	Grass, Soil    color.RGBA
	Stone          color.RGBA
}

var biomes = []Biome{
	{rgb(0x4a86d8), rgb(0xbfe4f4), [3]color.RGBA{rgb(0x94b8d0), rgb(0x5e9a78), rgb(0x3a7048)}, rgb(0xfff8ee),
		rgb(0x58b848), rgb(0x86583a), rgb(0x7e8494)},
	{rgb(0x141236), rgb(0x6a4a8a), [3]color.RGBA{rgb(0x4e3e78), rgb(0x382c62), rgb(0x241c44)}, rgb(0x7c76b0),
		rgb(0x8c5ad8), rgb(0x4c3a5e), rgb(0x5c5878)},
	{rgb(0x4a2c60), rgb(0xf4a660), [3]color.RGBA{rgb(0xc88468), rgb(0x9c5842), rgb(0x66382c)}, rgb(0xffdcbc),
		rgb(0xdcb878), rgb(0xc8965c), rgb(0xa8785a)},
}

func nodeCol(nd *Node) color.RGBA {
	switch nd.K {
	case nTree:
		return rgb(0x8a6040)
	case nOre:
		return items[nd.Ore].Col
	}
	return biomes[0].Stone
}

// buildSprites makes the level's art once.
func (g *Game) buildSprites() {
	b := biomes[g.lv.biome]
	art := g.lv.biome
	for i := range g.hills {
		g.hills[i] = makeHills(art, i, b.Hills[i])
	}
	for i := range g.trees {
		g.trees[i] = makeTree(art, i)
		g.clouds[i] = makeCloud(i + 1)
	}
	g.wall, g.mouth = makeWall(b.Soil), makeMouth(b.Stone)
	for i := range g.rocks {
		g.rocks[i] = makeRock(b.Stone, 0, i)
	}
	for _, o := range []int{itCopper, itIron, itCrystal, itEmber} {
		g.ores[o] = makeRock(b.Stone, o, o)
	}
	g.bakeGround()
	g.sky = ebiten.NewImage(1, 64)
	for y := 0; y < 64; y++ {
		k := float64(y/2) / 31
		mix := func(a, b uint8) uint8 { return uint8(float64(a)*(1-k) + float64(b)*k) }
		g.sky.Set(0, y, color.RGBA{mix(b.SkyTop.R, b.SkyLow.R), mix(b.SkyTop.G, b.SkyLow.G), mix(b.SkyTop.B, b.SkyLow.B), 255})
	}
}

var vignette = func() *ebiten.Image {
	const n = 64
	img := ebiten.NewImage(n, n)
	for y := 0; y < n; y++ {
		for x := 0; x < n; x++ {
			d := math.Hypot((float64(x)-31.5)/32, (float64(y)-31.5)/32)
			v := uint8(255 * (1 - .4*math.Pow(math.Max(0, d-.45)/.6, 2)))
			img.Set(x, y, color.RGBA{v, v, v, 255})
		}
	}
	return img
}()

var glowImg = func() *ebiten.Image {
	const n = 64
	px := make([]byte, n*n*4)
	for y := 0; y < n; y++ {
		for x := 0; x < n; x++ {
			d := math.Hypot(float64(x)-31.5, float64(y)-31.5) / 32
			v := byte(255 * math.Pow(math.Max(0, 1-d), 2))
			copy(px[(y*n+x)*4:], []byte{v, v, v, v})
		}
	}
	img := ebiten.NewImage(n, n)
	img.WritePixels(px)
	return img
}()

func glow(dst *ebiten.Image, x, y, r float64, c color.RGBA, a float64) {
	op := &ebiten.DrawImageOptions{Blend: blendAdd, Filter: ebiten.FilterLinear}
	op.GeoM.Translate(-32, -32)
	op.GeoM.Scale(r/32, r/32)
	op.GeoM.Translate(x, y)
	op.ColorScale.ScaleWithColor(c)
	op.ColorScale.ScaleAlpha(float32(a))
	dst.DrawImage(glowImg, op)
}

// World to screen
func (g *Game) sx(x float64) float64 { return (x - g.camX) * g.ts }
func (g *Game) sy(y float64) float64 { return (y - g.camY) * g.ts }

func (g *Game) drawWorld(dst *ebiten.Image) {
	l, ts := g.lv, g.ts
	W, H := float64(g.W), float64(g.H)
	b := biomes[l.biome]
	if l.kind == lkCave {
		g.drawBackWall(dst)
	} else {
		g.drawSky(dst)
	}
	for i := range l.nodes { // trees sway in the wind
		if nd := &l.nodes[i]; nd.K == nTree && math.Abs(g.sx(nd.X)-W/2) < W/2+ts*5 {
			im := g.trees[int(hash(int(nd.X*10), 0, 1)*3)]
			b := im.Bounds()
			op := &ebiten.DrawImageOptions{}
			op.GeoM.Translate(-float64(b.Dx()/2), -float64(b.Dy()))
			if hash(int(nd.X*10), 1, 1) > .5 {
				op.GeoM.Scale(-1, 1)
			}
			op.GeoM.Skew(math.Sin(g.time*1.3+nd.X)*.035+math.Sin(g.time*50)*nd.Shake*.4, 0)
			op.GeoM.Translate(math.Round(g.sx(nd.X)), math.Round(g.sy(nd.Y)+2))
			dst.DrawImage(im, op)
		}
	}
	// the ground, baked as pixel art
	for i, im := range g.gnd {
		if x := g.sx(float64(i * 512 / artPx)); x < W && x > -512 {
			op := &ebiten.DrawImageOptions{}
			op.GeoM.Translate(math.Round(x), math.Round(g.sy(g.gTop)))
			dst.DrawImage(im, op)
		}
	}
	if bot := g.sy(g.gTop) + float64(g.gnd[0].Bounds().Dy()); bot < H {
		img(dst, whiteImg, 0, math.Round(bot), W, H-bot+1, shade(b.Soil, .5))
	}
	g.drawLiving(dst)
	for i := range l.nodes {
		if nd := &l.nodes[i]; nd.K != nTree && math.Abs(g.sx(nd.X)-W/2) < W/2+ts*3 {
			g.drawNode(dst, nd)
		}
	}
	// exit portal: rings of pixels swirling upward
	px, py := g.sx(l.exitX), g.sy(l.exitY-1.6)
	rrect(dst, px-ts*1.1, py+ts*1.3, ts*2.2, ts*.35, 6, shade(b.Stone, .8))
	if l.portal {
		for i, c := range []color.RGBA{rgb(0x6040e0), rgb(0x60b0ff), rgb(0xe0f8ff)} {
			rx, ry := ts*(1-.25*float64(i)), ts*(1.3-.25*float64(i))
			for y := -ry; y < ry; y++ {
				w := math.Round(rx * math.Sqrt(1-y*y/(ry*ry)))
				if int(y+g.time*12+float64(i))%4 != 0 || i == 2 {
					img(dst, whiteImg, math.Round(px-w), math.Round(py+y), 2*w, 1, c)
				}
			}
		}
	}
	for _, d := range g.drops {
		cx, cy := center(&d.Body)
		g.drawIcon(dst, d.ID, g.sx(cx), g.sy(cy)+math.Round(math.Sin(g.time*4+cx)*1.5), ts*.55, 0)
	}
	for i := range g.ents {
		g.drawEnt(dst, &g.ents[i])
	}
	g.drawPlayer(dst)
	g.drawPet(dst)
	g.drawAmbient(dst, false)
	for _, p := range g.parts {
		if p.Text == "" {
			s := math.Max(1, math.Round(p.Size*ts*(1-p.Life/p.Max)))
			img(dst, whiteImg, math.Round(g.sx(p.X)), math.Round(g.sy(p.Y)), s, s, p.Col)
		}
	}
	g.light(dst)
	g.drawAmbient(dst, true)
	// glowing things on top of the light
	for _, s := range g.shots {
		x, y := math.Round(g.sx(s.X)), math.Round(g.sy(s.Y))
		glow(dst, x, y, ts*1.2, s.Col, .6)
		img(dst, whiteImg, x-2, y-2, 4, 4, s.Col)
		img(dst, whiteImg, x-1, y-1, 2, 2, color.White)
	}
	if l.biome == 1 { // fireflies
		for i := 0; i < 24; i++ {
			fx, fy := g.firefly(i)
			a := .5 + .4*math.Sin(g.time*2+float64(i))
			img(dst, whiteImg, math.Round(g.sx(fx)), math.Round(g.sy(fy)), 1, 1, alpha(rgb(0xc0ffc0), a))
			glow(dst, g.sx(fx), g.sy(fy), ts*.5, rgb(0x90ffb0), a*.5)
		}
	}
	if l.portal {
		glow(dst, px, py, ts*3, rgb(0x70a0ff), .35+.15*math.Sin(g.time*3))
	}
}

func (g *Game) drawSky(dst *ebiten.Image) {
	l, ts := g.lv, g.ts
	W, H := float64(g.W), float64(g.H)
	b := biomes[l.biome]
	op := &ebiten.DrawImageOptions{}
	op.GeoM.Scale(W, H/64)
	dst.DrawImage(g.sky, op)
	night := l.biome == 1
	if night {
		r := rand.New(rand.NewSource(3))
		for i := 0; i < 70; i++ {
			img(dst, whiteImg, math.Floor(r.Float64()*W), math.Floor(r.Float64()*H*.6), 1, 1, alpha(rgb(0xffffff), .3+.5*math.Abs(math.Sin(g.time+float64(i)))))
		}
	}
	sunX, sunY, sunR := W*.75, H*.18, math.Round(H*.06)
	sunC := []color.RGBA{rgb(0xfff4c0), rgb(0xe8e0ff), rgb(0xffd080), rgb(0xe8e0ff)}[l.biome]
	if l.biome == 2 {
		sunY, sunR = H*.42, math.Round(H*.1)
	}
	glow(dst, sunX, sunY, sunR*5, sunC, .35)
	circ(dst, math.Round(sunX), math.Round(sunY), sunR, sunC)
	for i := 0; i < 6; i++ {
		f := .04 + float64(i%3)*.02
		cx := math.Mod(float64(i)*W*.41+g.time*3*(1+float64(i%3))-g.camX*ts*f, W+100) - 90
		cy := H*(.05+.07*float64(i%4)) - (g.camY-10)*ts*.03
		op := &ebiten.DrawImageOptions{}
		op.GeoM.Translate(math.Round(cx), math.Round(cy))
		op.ColorScale.ScaleAlpha([]float32{.95, .3, .6, .35}[l.biome])
		dst.DrawImage(g.clouds[i%3], op)
	}
	if !night { // birds
		for i := 0; i < 3; i++ {
			x := math.Mod(g.time*(18+float64(i)*5)+float64(i)*170, W+60) - 30
			y := H*(.12+.05*float64(i)) + math.Sin(g.time*1.5+float64(i))*4
			blit(dst, spr([]string{"bird1", "bird2"}[int(g.time*6+float64(i))%2], rgb(0x404050)), x, y, 1, false, 1)
		}
	}
	// parallax hills: farther layers move less
	vh := H / ts
	for i, im := range g.hills {
		f := []float64{.1, .22, .4}[i]
		base := math.Round(H*.28 + (24-g.camY-vh/2)*ts*f + float64(i)*H*.08)
		for x := -math.Mod(math.Round(g.camX*ts*f), 640) - 640; x < W; x += 640 {
			op := &ebiten.DrawImageOptions{}
			op.GeoM.Translate(x, base)
			dst.DrawImage(im, op)
		}
		if bot := base + 190; bot < H {
			img(dst, whiteImg, 0, bot-1, W, H-bot+1, b.Hills[i])
		}
	}
}

// drawBackWall fills a cave's background with a dim wall of earth and stone.
func (g *Game) drawBackWall(dst *ebiten.Image) {
	ox, oy := math.Mod(g.camX*g.ts*.5, 128), math.Mod(g.camY*g.ts*.5, 128)
	for y := -oy; y < float64(g.H); y += 128 {
		for x := -ox; x < float64(g.W); x += 128 {
			op := &ebiten.DrawImageOptions{}
			op.GeoM.Translate(math.Round(x), math.Round(y))
			dst.DrawImage(g.wall, op)
		}
	}
}

func (g *Game) firefly(i int) (float64, float64) {
	return math.Mod(float64(i)*37.3+math.Sin(g.time*.3+float64(i))*4, float64(g.W)/g.ts) + g.camX,
		g.camY + math.Mod(float64(i)*13.7, float64(g.H)/g.ts) + math.Cos(g.time*.5+float64(i))*2
}

// light multiplies the world by a light map: the biome's light above ground, darkening a few
// tiles below the surface, plus the glow of the player, ores, spells, portal and glowing creatures.
func (g *Game) light(dst *ebiten.Image) {
	l, ts := g.lv, g.ts
	if g.lit == nil || g.lit.Bounds() != dst.Bounds() {
		g.lit = ebiten.NewImage(dst.Bounds().Dx(), dst.Bounds().Dy())
	}
	amb := biomes[l.biome].Amb
	if l.kind == lkCave {
		amb = rgb(0x403a4c)
	}
	g.lit.Fill(amb)
	var vs []ebiten.Vertex
	var is []uint16
	i0 := max(0, int(g.camX*res)-2)
	i1 := min(len(l.hs)-1, int((g.camX+float64(g.W)/ts)*res)+3)
	bot := g.camY + float64(g.H)/ts + 1
	for i := i0; i <= i1 && l.kind != lkCave; i++ {
		x, h := float64(i)/res, l.hs[i]
		for _, v := range [][2]float64{{.6, 1}, {3, .65}, {8, .22}, {math.Max(bot, h+8), .22}} {
			k := float32(v[1])
			vs = append(vs, ebiten.Vertex{DstX: float32(g.sx(x)), DstY: float32(g.sy(h + v[0])), SrcX: 1.5, SrcY: 1.5,
				ColorR: float32(amb.R) / 255 * k, ColorG: float32(amb.G) / 255 * k, ColorB: float32(amb.B) / 255 * k, ColorA: 1})
		}
		if i > i0 {
			a := uint16((i - i0 - 1) * 4)
			for r := uint16(0); r < 3; r++ {
				is = append(is, a+r, a+4+r, a+r+1, a+r+1, a+4+r, a+5+r)
			}
		}
	}
	g.lit.DrawTriangles(vs, is, whiteImg, &ebiten.DrawTrianglesOptions{Blend: ebiten.BlendCopy})
	// a soft shadow on the ground under each floating ledge
	for _, le := range l.ledges {
		mx := (le.X0 + le.X1) / 2
		if gy := l.ground(mx); gy-le.Y < 12 {
			op := &ebiten.DrawImageOptions{Filter: ebiten.FilterLinear}
			op.GeoM.Translate(-32, -32)
			op.GeoM.Scale((le.X1-le.X0)*.6*ts/32, ts*1.6/32)
			op.GeoM.Translate(g.sx(mx), g.sy(gy))
			op.ColorScale.Scale(0, 0, 0, float32(.55*(1-(gy-le.Y)/12)))
			g.lit.DrawImage(glowImg, op)
		}
	}
	cx, cy := center(&g.pl)
	pr := 7.0
	if g.hasPet("Lumen") {
		pr = 12
		glow(g.lit, g.sx(g.petX), g.sy(g.petY), ts*4, rgb(0x90ffe0), .8)
	}
	glow(g.lit, g.sx(cx), g.sy(cy), ts*pr, rgb(0xffd8a8), .8)
	for _, nd := range l.nodes {
		switch {
		case nd.K == nOre && l.kind == lkCave:
			glow(g.lit, g.sx(nd.X), g.sy(nd.Y-.5), ts*2.5, items[nd.Ore].Col, .5)
		}
	}
	for _, nd := range l.nodes {
		if nd.K == nOre && (nd.Ore == itCrystal || nd.Ore == itEmber) {
			glow(g.lit, g.sx(nd.X), g.sy(nd.Y-.5), ts*3.5, items[nd.Ore].Col, .7)
		}
		if nd.K == nTree && l.biome == 1 {
			glow(g.lit, g.sx(nd.X), g.sy(nd.Y-6), ts*6, rgb(0x70e0d0), .55)
		}
	}
	if l.portal {
		glow(g.lit, g.sx(l.exitX), g.sy(l.exitY-1.6), ts*6, rgb(0x90b0ff), .9)
	}
	for _, s := range g.shots {
		glow(g.lit, g.sx(s.X), g.sy(s.Y), ts*3, s.Col, .9)
	}
	for _, e := range g.ents {
		if k := kinds[e.K]; k.AI == aiShoot || k.AI >= aiQueen || e.K == 6 {
			ex, ey := center(&e.Body)
			glow(g.lit, g.sx(ex), g.sy(ey), ts*e.W*2.5, k.Col, .7)
		}
	}
	if l.biome == 1 {
		for i := 0; i < 24; i++ {
			fx, fy := g.firefly(i)
			glow(g.lit, g.sx(fx), g.sy(fy), ts*1.5, rgb(0x90ffb0), .4)
		}
	}
	op := &ebiten.DrawImageOptions{Blend: blendMul, Filter: ebiten.FilterLinear} // darker edges
	op.GeoM.Scale(float64(g.W)/64, float64(g.H)/64)
	g.lit.DrawImage(vignette, op)
	dst.DrawImage(g.lit, &ebiten.DrawImageOptions{Blend: blendMul})
}

func (g *Game) drawNode(dst *ebiten.Image, nd *Node) {
	ts := g.ts
	x, y := g.sx(nd.X)+math.Round(math.Sin(g.time*50)*nd.Shake*8), g.sy(nd.Y)
	switch nd.K {
	case nCave:
		g.drawCave(dst, nd)
		return
	case nChest:
		blit(dst, spr("chest", rgb(0x6a4428)), x, y+1, 1, false, 1)
		return
	case nOre:
		blit(dst, g.ores[nd.Ore], x, y+3, 1, false, 1)
	default:
		blit(dst, g.rocks[int(nd.X)%2], x, y+3, 1, int(nd.X*3)%2 == 0, 1)
	}
	if nd.HP < nd.Max { // damage bar
		rrect(dst, x-ts*.5, y-ts*1.8, ts, 2, 0, color.RGBA{0, 0, 0, 150})
		rrect(dst, x-ts*.5, y-ts*1.8, ts*nd.HP/nd.Max, 2, 0, rgb(0xffd870))
	}
}

// The wanderer: a red-scarfed traveller in a green tunic.
// pose says how to draw the hero.
type pose struct {
	f, walk, speed, air float64 // facing, walk phase, speed, air: 0 ground, -1 rising, 1 falling
	aim, lookX, lookY   float64 // front arm angle; where the eyes look
	squash              bool
	item, hat           int
	br                  float32
	col                 color.RGBA
}

func (g *Game) drawPlayer(dst *ebiten.Image) {
	p := &g.pl
	if g.inv0 > 0 && int(g.time*20)%2 == 0 {
		return
	}
	cx, cy := center(p)
	ps := pose{f: g.face, walk: g.walkT, speed: math.Abs(p.VX), squash: g.squash > 0, br: 1, col: classCols[g.cls],
		aim: math.Atan2(g.in.ay-cy, g.in.ax-cx), lookX: g.in.ax - cx, lookY: g.in.ay - cy}
	if !p.Ground {
		ps.air = math.Copysign(1, p.VY)
	}
	ps.hat = g.cls
	if g.inv0 > .6 {
		ps.br = 2
	}
	if id := g.inv[g.sel].ID; id != 0 && items[id].Kind != kMat {
		ps.item = id
	}
	if g.swing > 0 {
		ps.aim = g.swingDir + ((1-g.swing/g.swingLen)*2.2-1.1)*ps.f
	} else if ps.item == 0 && !g.in.use {
		ps.aim = 10 // hanging
	}
	g.drawHero(dst, math.Round(g.sx(cx)), math.Round(g.sy(p.Y+p.H)), ps)
	if id := ps.item; g.swing > 0 && id != 0 && items[id].Kind == kSword { // sword trail
		ox, oy := g.sx(cx), g.sy(cy)
		a0 := g.swingDir - 1.1*ps.f
		for i := 0; i < 8; i++ {
			t0, t1 := a0+(ps.aim-a0)*float64(i)/8, a0+(ps.aim-a0)*float64(i+1)/8
			poly(dst, alpha(items[id].Col, .06+.04*float64(i)), ox+math.Cos(t0)*g.ts*1.2, oy+math.Sin(t0)*g.ts*1.2, ox+math.Cos(t0)*g.ts*2.3, oy+math.Sin(t0)*g.ts*2.3,
				ox+math.Cos(t1)*g.ts*2.3, oy+math.Sin(t1)*g.ts*2.3, ox+math.Cos(t1)*g.ts*1.2, oy+math.Sin(t1)*g.ts*1.2)
		}
	}
}

// drawHero draws the player with feet at (cx, by), built from a head, a body and pixel limbs.
func (g *Game) drawHero(dst *ebiten.Image, cx, by float64, ps pose) {
	f, ph := ps.f, ps.walk
	dot := func(x, y, w, h float64, c color.RGBA) {
		img(dst, whiteImg, math.Round(x), math.Round(y), w, h, shade(c, float64(ps.br)))
	}
	ol, skin, cc := palette['o'], palette['s'], ps.col
	// legs swing with the walk, tuck on the way up and spread on the way down
	mv := math.Min(1, ps.speed/3)
	fl, fy, bl, bly, bob := 0.0, 0.0, 0.0, 0.0, 0.0
	switch {
	case ps.air < 0:
		fl, fy, bl, bly = 1, -2, -1, -1
	case ps.air > 0:
		fl, bl = 2, -2
	case ps.speed > .5:
		fl, bl = math.Round(math.Sin(ph)*2.5), -math.Round(math.Sin(ph)*2.5)
		fy, bly = -math.Round(math.Max(0, math.Cos(ph))*1.5), -math.Round(math.Max(0, -math.Cos(ph))*1.5)
		bob = -math.Round(math.Abs(math.Cos(ph)))
	default:
		bob = math.Round(math.Sin(g.time*2.5)*.5 + .5)
	}
	if ps.squash {
		bob += 2
	}
	leg := func(dx, dy float64, c color.RGBA) { // shaded, no black outline, so legs stay readable
		x, y := cx+dx*f-1, by-7+dy
		dot(x, y, 3, 5, shade(c, .6))
		dot(x+(1-f)/2, y, 2, 5, c)
		dot(x+f, y+4, 3, 3, palette['K'])
		dot(x+f+(1-f)/2, y+4, 2, 2, palette['k'])
	}
	bodyTop := by - 13 + bob
	arm := func(sx, sy, a float64, c color.RGBA) (float64, float64) {
		ex, ey := sx+math.Cos(a)*5, sy+math.Sin(a)*5
		for pass := 0; pass < 2; pass++ { // a 2px sleeve with a darker underside, then the hand
			for t := 0.0; t < .75; t += .15 {
				x, y := sx+(ex-sx)*t-.5, sy+(ey-sy)*t-.5
				if pass == 0 {
					dot(x, y+1, 2, 2, shade(c, .55))
				} else {
					dot(x, y, 2, 2, c)
				}
			}
		}
		dot(ex-1, ey-.5, 2, 2, palette['S'])
		dot(ex-1, ey-1, 2, 1, skin)
		return ex, ey
	}
	aim := ps.aim
	if aim == 10 { // the front arm hangs and swings with the walk
		aim = math.Pi/2 - f*(.25+math.Sin(ph)*.5*mv)
	}
	arm(cx-2*f, bodyTop+3, math.Pi/2+f*math.Sin(ph)*.6*mv, shade(cc, .7))
	leg(bl, bly, palette['P'])
	leg(fl, fy, palette['p'])
	blit(dst, spr("pbody", cc), cx, bodyTop+8, 1, f < 0, ps.br)
	front := func() {
		hx, hy := arm(cx+f, bodyTop+3, aim, cc)
		if ps.item != 0 {
			g.drawIcon(dst, ps.item, hx+math.Cos(aim)*3, hy+math.Sin(aim)*3, 10, aim+math.Pi/4)
		}
	}
	if math.Sin(aim) < -.3 { // reaching up: the arm goes behind the head
		front()
	}
	// head, nodding toward what it looks at, with eyes that follow it and blink now and then
	look := math.Max(-1, math.Min(1, math.Round(ps.lookY/3)))
	hx, hy := cx+f, bodyTop+2+math.Max(0, look)
	blit(dst, spr("phead", color.RGBA{}), hx, hy, 1, f < 0, ps.br)
	ex := math.Round(math.Max(-1, math.Min(1, ps.lookX*f/4)))
	eh := 2.0
	if math.Mod(g.time, 3.7) < .12 {
		eh = 1
	}
	for _, col := range []float64{7, 10} {
		x := col + ex
		if f < 0 {
			x = 13 - x
		}
		dot(hx-7+x, hy-7+look+2-eh, 1, eh, ol)
	}
	blit(dst, spr(fmt.Sprint("hat", ps.hat), cc), hx, hy-7, 1, f < 0, ps.br)
	if math.Sin(aim) >= -.3 {
		front()
	}
}

// classCols dress the player for each class.
var classCols = []color.RGBA{rgb(0x5a78c8), rgb(0x4a9a50), rgb(0x8a5ad0), rgb(0xd0883a), rgb(0xa84a3a), rgb(0xe0d8c8), rgb(0xe8c040)}

var entSprite = []string{"gloop1", "buzz", "tusk", "spore", "moth", "wisp", "shard", "tusk", "spore", "star"}

func (g *Game) drawEnt(dst *ebiten.Image, e *Ent) {
	kd := kinds[e.K]
	ts := g.ts
	name := entSprite[e.K]
	switch e.K {
	case 1, 4:
		name += []string{"1", "2"}[int(g.time*14)%2]
	case 5:
		name += []string{"1", "2"}[int(g.time*6)%2]
	case 0:
		if e.Ground && int(g.time*3+e.X)%2 == 0 {
			name = "gloop2"
		}
	case 2, 7:
		if math.Abs(e.VX) > .5 && int(g.time*10)%2 == 0 {
			name = "tusk2"
		}
	}
	sc := 1
	if kd.AI >= aiBoar {
		sc = 3
	}
	var br float32 = 1
	if e.Hurt > 0 {
		br = 2.5
	}
	x, by := g.sx(e.X+e.W/2), g.sy(e.Y+e.H)
	// squash and stretch: breathe when still, bob and lean when walking, stretch in the air
	ph := g.time*11 + e.X*3
	sx, sy, rot := 1.0, 1+math.Sin(g.time*3+e.X)*.05, 0.0
	switch {
	case kd.AI == aiFly || kd.AI == aiShoot || kd.AI == aiStar || kd.AI == aiQueen:
		by += math.Round(math.Sin(g.time*5+e.X) * 1.5)
		rot = math.Max(-.3, math.Min(.3, e.VX*.05))
	case !e.Ground:
		sx, sy = .85, 1.2
	case kd.AI == aiHop:
		k := math.Max(0, math.Sin(g.time*4+e.X))
		sx, sy = 1+k*.18, 1-k*.18
	case math.Abs(e.VX) > .5:
		by -= math.Round(math.Abs(math.Sin(ph)) * 1.5)
		rot = math.Sin(ph) * .07
	}
	if e.Hurt > 0 {
		sx, sy = sx*1.2, sy*.82
	}
	sx *= float64(sc)
	sy *= float64(sc)
	if e.Dir < 0 {
		sx = -sx
	}
	im := spr(name, kd.Col)
	b := im.Bounds()
	op := &ebiten.DrawImageOptions{}
	op.GeoM.Translate(-float64(b.Dx())/2, -float64(b.Dy()))
	op.GeoM.Scale(sx, sy)
	op.GeoM.Rotate(rot)
	op.GeoM.Translate(math.Round(x), math.Round(by))
	op.ColorScale.Scale(br, br, br, 1)
	dst.DrawImage(im, op)
	if m := kd.HP * (1 + .12*float64(g.lv.idx)); kd.AI < aiBoar && e.HP < m {
		w := e.W * ts
		rrect(dst, x-w/2, g.sy(e.Y)-4, w, 2, 0, color.RGBA{0, 0, 0, 150})
		rrect(dst, x-w/2, g.sy(e.Y)-4, w*e.HP/m, 2, 0, rgb(0xff6060))
	}
}

// drawIcon draws an item's pixel sprite centred on (x,y), about s pixels across, turned by a.
func (g *Game) drawIcon(dst *ebiten.Image, id int, x, y, s, a float64) {
	name, c := "ishard", rgb(0xffd860)
	if id >= 0 {
		it := items[id]
		c = it.Col
		name = map[int]string{kPick: "ipick", kSword: "isword", kWand: "iwand", kArmor: "iarmor", kBomb: "ibomb", kHeal: "isalve"}[it.Kind]
		if name == "" {
			name = map[int]string{itBerry: "iberry", itMeat: "imeat", itRoast: "imeat", itGel: "igel", itWood: "iwood", itFiber: "ifiber"}[id]
		}
		if name == "" {
			name = "iore"
		}
	}
	im := spr(name, c)
	b := im.Bounds()
	op := &ebiten.DrawImageOptions{}
	op.GeoM.Translate(-float64(b.Dx())/2, -float64(b.Dy())/2)
	op.GeoM.Rotate(a)
	sc := math.Max(1, math.Round(s/10))
	op.GeoM.Scale(sc, sc)
	op.GeoM.Translate(math.Round(x), math.Round(y))
	dst.DrawImage(im, op)
	if id == itCrystal || id == itEmber || id < 0 || id >= 0 && items[id].Kind == kWand {
		glow(dst, x, y, s*.9, c, .3)
	}
}
