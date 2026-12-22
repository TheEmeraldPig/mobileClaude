-- The people of Bonk City. The server decides where they walk and who got hit;
-- clients draw them (see client/PedRenderer).
local ReplicatedStorage = game:GetService("ReplicatedStorage")
local Shared = ReplicatedStorage.Shared
local Remotes = ReplicatedStorage.Remotes
local Config = require(Shared.Config)
local City = require(Shared.City)
local PedPath = require(Shared.PedPath)

local Peds = {}

local rng = Random.new()
local nodes = City.graph()
local alive = {} -- id -> person
local nextId = 0
local pending = {} -- times when the next people may appear

local function pickKind(): number
	local total = 0
	for _, kind in Config.PEDS do
		total += kind.weight
	end
	local roll = rng:NextNumber() * total
	for index, kind in Config.PEDS do
		roll -= kind.weight
		if roll <= 0 then
			return index
		end
	end
	return 1
end

-- What gets sent to clients
local function pack(ped)
	return { ped.id, ped.kind, ped.a, ped.b, ped.t0, ped.speed, ped.panic }
end

local function walkTo(ped, from: Vector3, node: number, now: number, panic: boolean)
	ped.a = from
	ped.b = nodes[node].pos + ped.jitter
	ped.t0 = now
	ped.panic = panic
	ped.speed = Config.PEDS[ped.kind].speed * (if panic then 1.8 else 1)
end

local function spawnPed(cars, now: number)
	-- Try to appear out of sight
	local node = 1
	for _ = 1, 8 do
		node = rng:NextInteger(1, #nodes)
		local clear = true
		for _, car in cars do
			if (car.position - nodes[node].pos).Magnitude < 120 then
				clear = false
				break
			end
		end
		if clear then
			break
		end
	end
	nextId += 1
	local ped = {
		id = nextId,
		kind = pickKind(),
		-- Everyone keeps to their own line so crowds don't stack up
		jitter = Vector3.new(rng:NextNumber(-4, 4), 0, rng:NextNumber(-4, 4)),
		from = node,
		to = node,
	}
	ped.to = nodes[node].links[rng:NextInteger(1, #nodes[node].links)]
	walkTo(ped, nodes[node].pos + ped.jitter, ped.to, now, false)
	alive[ped.id] = ped
	return ped
end

local function nextWalk(ped, now: number)
	local links = nodes[ped.to].links
	local choice = links[rng:NextInteger(1, #links)]
	if choice == ped.from and #links > 1 then
		choice = links[rng:NextInteger(1, #links)] -- turning straight back is rare
	end
	ped.from, ped.to = ped.to, choice
	walkTo(ped, ped.b, choice, now, false)
end

-- Run to whichever end of the current path is away from the car
local function flee(ped, position: Vector3, car, now: number)
	local away = position - car.position
	local toFront = (nodes[ped.to].pos - position):Dot(away)
	local toBack = (nodes[ped.from].pos - position):Dot(away)
	if toBack > toFront then
		ped.from, ped.to = ped.to, ped.from
	end
	walkTo(ped, position, ped.to, now, true)
end

-- cars: list of { position, velocity }
function Peds.step(cars, now: number)
	local changed = {}
	local count = 0
	for _, ped in alive do
		count += 1
		local position, arrived = PedPath.position(ped, now)
		if arrived then
			nextWalk(ped, now)
			table.insert(changed, pack(ped))
		elseif not ped.panic then
			for _, car in cars do
				local gap = position - car.position
				if gap.Magnitude < Config.PANIC_RANGE and car.velocity.Magnitude > 20 and car.velocity:Dot(gap) > 0 then
					flee(ped, position, car, now)
					table.insert(changed, pack(ped))
					break
				end
			end
		end
	end
	-- Refill the streets, a short while after each hit
	local waiting = 0
	for index = #pending, 1, -1 do
		if now >= pending[index] then
			table.remove(pending, index)
		else
			waiting += 1
		end
	end
	for _ = 1, Config.PED_COUNT - count - waiting do
		table.insert(changed, pack(spawnPed(cars, now)))
	end
	if #changed > 0 then
		Remotes.PedMove:FireAllClients(changed)
	end
end

function Peds.sendAll(player)
	local list = {}
	for _, ped in alive do
		table.insert(list, pack(ped))
	end
	Remotes.PedMove:FireClient(player, list)
end

-- A client says it hit `id`. Returns the kind and place if that is believable.
function Peds.tryHit(player, id, car, now: number)
	local ped = if type(id) == "number" then alive[id] else nil
	if not ped then
		return nil
	end
	local position = PedPath.position(ped, now)
	local reach = car.spec.length / 2 + 8 + car.velocity.Magnitude * 0.35 -- allows for lag
	if car.velocity.Magnitude < Config.HIT_SPEED * 0.4 or (position - car.position).Magnitude > reach then
		-- Not believable: put the person back on that player's screen
		Remotes.PedMove:FireClient(player, { pack(ped) })
		return nil
	end
	alive[id] = nil
	table.insert(pending, now + Config.PED_RESPAWN)
	return Config.PEDS[ped.kind], position
end

return Peds
