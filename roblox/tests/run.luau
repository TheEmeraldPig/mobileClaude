-- Runs the game's code outside Roblox with stand-in instances.
--   lune run tests/run.luau
-- Optional: ROBLOX_TYPES=<globalTypes.d.luau> also checks every property name,
-- and SCENE=<file.json> writes the built scene out.
local fs = require("@lune/fs")
local luau = require("@lune/luau")
local process = require("@lune/process")
local roblox = require("@lune/roblox")
local serde = require("@lune/serde")

local Vector3, CFrame, Enum = roblox.Vector3, roblox.CFrame, roblox.Enum

---------------------------------------------------------------- stand-ins
local known -- class -> { base, props }
if process.env.ROBLOX_TYPES then
	known = {}
	local class
	for line in string.gmatch(fs.readFile(process.env.ROBLOX_TYPES), "[^\n]+") do
		local name, base = string.match(line, "^declare%s+%a*%s*%a*%s*class (%w+) extends (%w+)")
		if not name then
			name, base = string.match(line, "^declare%s+extern type (%w+) extends (%w+)")
		end
		name = name or string.match(line, "^declare%s+extern type (%w+) with") or string.match(line, "^declare class (%w+)")
		if name then
			class = { base = base, props = {} }
			known[name] = class
		elseif class then
			local prop = string.match(line, "^%s+(%w+):") or string.match(line, "^%s+read (%w+):")
			if prop then
				class.props[prop] = true
			end
		end
	end
	assert(known.Part and known.TextLabel, "could not read the type file")
end

local function hasProp(class: string, prop: string): boolean
	local at = known[class]
	while at do
		if at.props[prop] then
			return true
		end
		at = known[at.base]
	end
	return false
end

local checked = 0
local signal = {
	Connect = function() end,
	Once = function() end,
}
local methods = {}
local children = setmetatable({}, { __mode = "k" }) :: any
function methods.GetPropertyChangedSignal()
	return signal
end
methods.GetAttributeChangedSignal = methods.GetPropertyChangedSignal
function methods.SetAttribute(self, key, value)
	self.__attributes[key] = value
end
function methods.GetAttribute(self, key)
	return self.__attributes[key]
end
function methods.GetChildren(self)
	return children[self]
end
function methods.FindFirstChild(self, name)
	for _, child in children[self] do
		if child.Name == name then
			return child
		end
	end
	return nil
end
methods.WaitForChild = methods.FindFirstChild
function methods.Emit() end
function methods.Destroy(self)
	self.Parent = nil
end

local function newInstance(class: string)
	local data = { __attributes = {}, ClassName = class, Name = class } :: any
	if class == "Part" or class == "WedgePart" or class == "VehicleSeat" then
		data.CFrame = CFrame.new()
		data.Transparency = 0
	end
	local object = setmetatable({}, {
		__index = function(self, key)
			if key == "Position" and data.CFrame then
				return data.CFrame.Position
			end
			local value = data[key]
			if value ~= nil then
				return value
			end
			if methods[key] then
				return methods[key]
			end
			if key == "Activated" or key == "InputBegan" or key == "InputEnded" then
				return signal
			end
			return methods.FindFirstChild(self, key)
		end,
		__newindex = function(self, key, value)
			if known then
				assert(hasProp(class, key), `{class} has no property {key}`)
				checked += 1
			end
			if key == "Position" and data.CFrame then
				data.CFrame = CFrame.new(value)
			elseif key == "Parent" then
				if data.Parent then
					local list = children[data.Parent]
					local at = table.find(list, self)
					if at then
						table.remove(list, at)
					end
				end
				data.Parent = value
				if value then
					table.insert(children[value], self)
				end
			else
				data[key] = value
			end
		end,
	})
	children[object] = {}
	return object
end

local RandomShim = {}
function RandomShim.new(seed)
	local state = (seed or 12345) % 2147483647 + 1
	local function roll()
		state = state * 48271 % 2147483647
		return state / 2147483647
	end
	roll()
	return {
		NextNumber = function(_, a, b)
			return (a or 0) + roll() * ((b or 1) - (a or 0))
		end,
		NextInteger = function(_, a, b)
			return math.min(b, a + math.floor(roll() * (b - a + 1)))
		end,
	}
end

local clock = 1000
local workspaceShim = newInstance("Workspace")
local camera = newInstance("Camera")
camera.ViewportSize = roblox.Vector2.new(1280, 720)
rawset(getmetatable(workspaceShim), "__newindex", nil)
methods.GetServerTimeNow = function()
	return clock
end
local moved
methods.BulkMoveTo = function(_, parts, frames)
	assert(#parts == #frames)
	moved = #parts
	for index, p in parts do
		p.CFrame = frames[index]
	end
end

local sent = {} -- remote name -> last payloads
local remotes = setmetatable({}, {
	__index = function(_, name)
		return {
			FireAllClients = function(_, payload)
				sent[name] = payload
			end,
			FireClient = function(_, _, payload)
				sent[name] = payload
			end,
			FireServer = function() end,
		}
	end,
})

local shared = setmetatable({}, {
	__index = function(_, name)
		return { file = "src/shared/" .. name }
	end,
})
local localPlayer = newInstance("Player")
local playerGui = newInstance("PlayerGui")
playerGui.Name = "PlayerGui"
playerGui.Parent = localPlayer
localPlayer:SetAttribute("Points", 0)
local services = {
	ReplicatedStorage = { Shared = shared, Remotes = remotes },
	Players = { LocalPlayer = localPlayer },
	Debris = { AddItem = function() end },
	TweenService = {},
}
local loaded = {}
local env = {
	Instance = { new = newInstance },
	Random = RandomShim,
	Vector3 = Vector3,
	CFrame = CFrame,
	Enum = Enum,
	workspace = setmetatable({ CurrentCamera = camera }, { __index = workspaceShim }),
	task = { delay = function() end, spawn = function() end, wait = function() end },
	game = {
		GetService = function(_, name)
			return assert(services[name], name)
		end,
	},
}
for _, name in { "Color3", "UDim", "UDim2", "Vector2", "PhysicalProperties", "ColorSequence", "NumberRange", "NumberSequence", "Rect" } do
	env[name] = (roblox :: any)[name]
end
children[env.workspace] = children[workspaceShim]

local function load(path: string)
	if not loaded[path] then
		local scope = table.clone(env) :: any
		scope.script = { Parent = shared }
		scope.require = function(target)
			return load(target.file)
		end
		loaded[path] = luau.load(fs.readFile(path .. ".luau"), { debugName = path, environment = scope, injectGlobals = true })()
	end
	return loaded[path]
end

---------------------------------------------------------------- tests
local failures = 0
local function test(name: string, run: () -> ())
	local ok, problem = pcall(run)
	print((if ok then "ok    " else "FAIL  ") .. name .. (if ok then "" else "\n      " .. tostring(problem)))
	if not ok then
		failures += 1
	end
end

local Config = load("src/shared/Config")
local Drive = load("src/shared/Drive")
local Scoring = load("src/shared/Scoring")
local City = load("src/shared/City")
local PedPath = load("src/shared/PedPath")
local cityFolder
local cars = {}

test("combo grows, caps and expires", function()
	local state = { combo = 0 }
	local total = 0
	for n = 1, 7 do
		total += (Scoring.hit(state, 10, n))
	end
	assert(total == 10 + 20 + 30 + 40 + 50 + 50 + 50, total)
	assert(Scoring.hit(state, 10, 7 + Config.COMBO_WINDOW + 0.1) == 10)
end)

test("every car reaches its top speed, boosts past it, and stops", function()
	for _, car in Config.CARS do
		local speed = 0
		for _ = 1, 60 * 4 do
			speed = Drive.speed(speed, 1, false, car, 1 / 60)
		end
		assert(speed == car.speed, car.name)
		for _ = 1, 60 * 4 do
			speed = Drive.speed(speed, 0, true, car, 1 / 60)
		end
		assert(speed == car.speed * 1.5)
		for _ = 1, 60 * 2 do
			speed = Drive.speed(speed, -1, false, car, 1 / 60)
		end
		assert(speed < 0, "brakes then reverses")
		for _ = 1, 60 * 3 do
			speed = Drive.speed(speed, 0, false, car, 1 / 60)
		end
		assert(speed == 0)
	end
	assert(Drive.yaw(50, 1, Config.CARS[1]) < 0 and Drive.yaw(-20, 1, Config.CARS[1]) > 0)
end)

test("city builds, and no path or car spawn runs into anything solid", function()
	local CityBuilder = load("src/server/CityBuilder")
	cityFolder = CityBuilder.build(env.workspace)
	CityBuilder.crates(env.workspace)
	CityBuilder.crates(env.workspace)
	local solid = {}
	for _, p in cityFolder:GetChildren() do
		if p.CanCollide ~= false and p.Name ~= "Ground" then
			table.insert(solid, p)
		end
	end
	print(`      {#cityFolder:GetChildren()} parts, {#solid} solid`)
	local function clear(point, margin)
		for _, p in solid do
			local d = p.CFrame:PointToObjectSpace(point)
			if math.abs(d.X) < p.Size.X / 2 + margin and math.abs(d.Y) < p.Size.Y / 2 and math.abs(d.Z) < p.Size.Z / 2 + margin then
				error(`{p.Name} at {p.Position} blocks {point}`)
			end
		end
	end
	local nodes = City.graph()
	for _, node in nodes do
		assert(#node.links >= 2)
		for _, other in node.links do
			for step = 0, 20 do
				clear(node.pos:Lerp(nodes[other].pos, step / 20) + Vector3.new(0, 1, 0), 0)
			end
		end
	end
	for _, spot in City.crossings() do
		clear(spot + Vector3.new(0, 2, 0), 15)
	end
end)

test("all cars build with everything attached and wheels on the road", function()
	local CarBuilder = load("src/server/CarBuilder")
	for index, spec in Config.CARS do
		local car = CarBuilder.build(spec, Vector3.new(index * 30 - 90, 0, -60))
		table.insert(cars, car)
		assert(car.Seat.ClassName == "VehicleSeat" and car.PrimaryPart.Name == "Chassis")
		local low = math.huge
		for _, p in car:GetChildren() do
			if string.sub(p.Name, 1, 4) == "Ball" then
				low = math.min(low, p.Position.Y - p.Size.Y / 2)
			end
		end
		assert(low > 0 and low < 0.5, low)
		for _, corner in { "FL", "FR", "BL", "BR" } do
			assert(methods.FindFirstChild(car.PrimaryPart, "Wheel" .. corner))
		end
		-- Chassis must clear the road
		assert(car.PrimaryPart.Position.Y - 0.7 - low > 0.5)
	end
end)

test("people walk, panic, get hit once, and come back", function()
	local Peds = load("src/server/Peds")
	local Renderer = load("src/client/PedRenderer")
	local car = { position = Vector3.new(60, 2, 60), velocity = Vector3.new(80, 0, 0), spec = Config.CARS[1] }
	local seen, panicked, hits = {}, 0, 0
	for tick = 1, 5 * 180 do
		clock += 0.2
		sent.PedMove = nil
		-- A car driving laps along the sidewalks
		local lap = City.PITCH * 2 - City.PATH
		local a = tick * 0.12
		local before = car.position
		car.position = Vector3.new(math.clamp(math.cos(a) * 1.4, -1, 1) * lap, 2, math.clamp(math.sin(a) * 1.4, -1, 1) * lap)
		car.velocity = (car.position - before) * 5
		Peds.step({ car }, clock)
		for _, data in sent.PedMove or {} do
			seen[data[1]] = data
			panicked += if data[7] then 1 else 0
			Renderer.move(data)
		end
		Renderer.step(0.2, Vector3.zero)
		for id, data in seen do
			local at = PedPath.position({ a = data[3], b = data[4], t0 = data[5], speed = data[6] }, clock)
			assert(math.abs(at.X) < City.HALF and math.abs(at.Z) < City.HALF, "left the city")
			if car.velocity.Magnitude > 20 and (at - car.position).Magnitude < 7 then
				local kind = Peds.tryHit(nil, id, car, clock)
				assert(kind, "a fair hit was refused")
				assert(Peds.tryHit(nil, id, car, clock) == nil, "same person counted twice")
				Renderer.launch(id, car.velocity)
				seen[id] = nil
				hits += 1
			end
		end
	end
	local count = 0
	for _ in seen do
		count += 1
	end
	print(`      3 minutes: {hits} hits, {panicked} panics, {count} people now, {moved} body parts drawn`)
	assert(hits > 5 and panicked > 5)
	assert(count >= Config.PED_COUNT - 10 and count <= Config.PED_COUNT)
	-- Cheating: claiming someone on the far side of town
	for id, data in seen do
		if (data[3] - car.position).Magnitude > 150 and (data[4] - car.position).Magnitude > 150 then
			assert(Peds.tryHit(nil, id, car, clock) == nil)
			break
		end
	end
end)

test("the screen layout builds", function()
	local Hud = load("src/client/Hud")
	Hud.addBoostButton(function() end)
	Hud.showResults({ { name = "A", score = 5 } })
	Hud.step({ speed = 10, boost = 0.5 })
	localPlayer:SetAttribute("Points", 3000)
end)

if known then
	print(`checked {checked} property names against Roblox's own list`)
end

if process.env.SCENE then
	local out = {}
	local function dump(object)
		for _, child in children[object] do
			if child.Size and child.CFrame and child.Transparency < 1 then
				table.insert(out, {
					c = { child.CFrame:GetComponents() },
					s = { child.Size.X, child.Size.Y, child.Size.Z },
					k = { child.Color.R, child.Color.G, child.Color.B },
					t = child.Transparency,
					shape = if child.ClassName == "WedgePart" then "Wedge" elseif child.Shape then child.Shape.Name else "Block",
				})
			end
			dump(child)
		end
	end
	for _, car in cars do
		car.Parent = env.workspace
	end
	dump(env.workspace)
	fs.writeFile(process.env.SCENE, serde.encode("json", out))
	print(`wrote {#out} parts`)
end

process.exit(if failures > 0 then 1 else 0)
