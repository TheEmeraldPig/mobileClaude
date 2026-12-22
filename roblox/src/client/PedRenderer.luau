-- Draws the people, animates them, and sends them flying.
local Debris = game:GetService("Debris")
local ReplicatedStorage = game:GetService("ReplicatedStorage")
local Shared = ReplicatedStorage.Shared
local Config = require(Shared.Config)
local PedPath = require(Shared.PedPath)

local PedRenderer = {}

local DRAW_RANGE = 330
local SKIN = {
	Color3.fromRGB(255, 220, 185),
	Color3.fromRGB(225, 170, 125),
	Color3.fromRGB(165, 110, 75),
	Color3.fromRGB(105, 70, 50),
}
local SHIRTS = {
	Color3.fromRGB(235, 90, 90),
	Color3.fromRGB(90, 140, 235),
	Color3.fromRGB(120, 200, 110),
	Color3.fromRGB(240, 170, 220),
	Color3.fromRGB(245, 245, 245),
	Color3.fromRGB(130, 90, 200),
}
local TROUSERS = { Color3.fromRGB(50, 60, 95), Color3.fromRGB(80, 70, 60), Color3.fromRGB(45, 45, 50) }

-- name, size, joint position (from the feet), centre relative to the joint, swing direction
local BODY = {
	{ "Torso", Vector3.new(2, 2, 1), Vector3.new(0, 3, 0), Vector3.zero, 0 },
	{ "Head", Vector3.new(1.3, 1.3, 1.3), Vector3.new(0, 4.65, 0), Vector3.zero, 0 },
	{ "LegL", Vector3.new(0.95, 2, 0.95), Vector3.new(-0.5, 2, 0), Vector3.new(0, -1, 0), 1 },
	{ "LegR", Vector3.new(0.95, 2, 0.95), Vector3.new(0.5, 2, 0), Vector3.new(0, -1, 0), -1 },
	{ "ArmL", Vector3.new(0.9, 2, 0.9), Vector3.new(-1.45, 3.8, 0), Vector3.new(0, -0.8, 0), -1 },
	{ "ArmR", Vector3.new(0.9, 2, 0.9), Vector3.new(1.45, 3.8, 0), Vector3.new(0, -0.8, 0), 1 },
}

local folder = Instance.new("Folder")
folder.Name = "People"
folder.Parent = workspace

PedRenderer.peds = {} -- id -> person
local peds = PedRenderer.peds

local function create(id: number, kindIndex: number)
	local kind = Config.PEDS[kindIndex]
	local rng = Random.new(id) -- same looks on every screen
	local skin = SKIN[rng:NextInteger(1, #SKIN)]
	local shirt = kind.tint or SHIRTS[rng:NextInteger(1, #SHIRTS)]
	local trousers = TROUSERS[rng:NextInteger(1, #TROUSERS)]
	local model = Instance.new("Model")
	model.Name = kind.name
	local parts = {}
	for index, piece in BODY do
		local name = piece[1]
		local p = Instance.new("Part")
		p.Name = name
		p.Size = piece[2] * kind.scale
		p.Anchored = true
		p.CanCollide = false
		p.CanQuery = false
		p.CanTouch = false
		p.TopSurface = Enum.SurfaceType.Smooth
		p.BottomSurface = Enum.SurfaceType.Smooth
		p.Material = if kind.gold then Enum.Material.Neon else Enum.Material.SmoothPlastic
		p.Color = if kind.gold then shirt
			elseif name == "Torso" then shirt
			elseif index == 3 or index == 4 then trousers
			else skin
		p.CastShadow = name == "Torso"
		if name == "Head" then
			local face = Instance.new("Decal")
			face.Texture = "rbxasset://textures/face.png"
			face.Face = Enum.NormalId.Front
			face.Parent = p
		end
		p.Parent = model
		parts[index] = p
	end
	return { id = id, kind = kind, model = model, parts = parts, phase = rng:NextNumber(0, 6), facing = Vector3.new(0, 0, -1) }
end

-- One entry of the server's PedMove list
function PedRenderer.move(data)
	local id = data[1]
	local ped = peds[id]
	if not ped then
		ped = create(id, data[2])
		peds[id] = ped
	end
	ped.a, ped.b, ped.t0, ped.speed, ped.panic = data[3], data[4], data[5], data[6], data[7]
end

local function pose(ped, position: Vector3, list, frames)
	local scale = ped.kind.scale
	local base = CFrame.lookAt(position, position + ped.facing)
	local swing = math.sin(ped.phase) * (if ped.panic then 1.1 else 0.7)
	for index, piece in BODY do
		local angle = swing * piece[5]
		if ped.panic and index >= 5 then
			angle = math.pi + swing * 0.5 -- arms up, screaming
		end
		table.insert(list, ped.parts[index])
		table.insert(frames, base * CFrame.new(piece[3] * scale) * CFrame.Angles(angle, 0, 0) * CFrame.new(piece[4] * scale))
	end
end

function PedRenderer.step(dt: number, focus: Vector3)
	local now = workspace:GetServerTimeNow()
	local list, frames = {}, {}
	for _, ped in peds do
		local target = PedPath.position(ped, now)
		-- Glide to the target so changes of mind never look like teleports
		local shown = ped.position
		shown = if shown and (shown - target).Magnitude < 20 then shown:Lerp(target, 1 - math.exp(-12 * dt)) else target
		ped.position = shown
		local heading = ped.b - ped.a
		if heading.Magnitude > 0.1 then
			local turned = ped.facing:Lerp(heading.Unit, 1 - math.exp(-10 * dt))
			ped.facing = if turned.Magnitude > 0.1 then turned.Unit else heading.Unit
		end
		if (shown - focus).Magnitude < DRAW_RANGE then
			ped.phase += dt * (3 + ped.speed * 0.6)
			ped.model.Parent = folder
			pose(ped, shown, list, frames)
		else
			ped.model.Parent = nil
		end
	end
	workspace:BulkMoveTo(list, frames, Enum.BulkMoveMode.FireCFrameChanged)
end

local function poof(position: Vector3, color: Color3)
	local anchor = Instance.new("Part")
	anchor.Anchored = true
	anchor.CanCollide = false
	anchor.CanQuery = false
	anchor.CanTouch = false
	anchor.Transparency = 1
	anchor.Size = Vector3.one
	anchor.Position = position
	local stars = Instance.new("ParticleEmitter")
	stars.Enabled = false
	stars.Color = ColorSequence.new(color)
	stars.Lifetime = NumberRange.new(0.4, 0.9)
	stars.Speed = NumberRange.new(12, 28)
	stars.SpreadAngle = Vector2.new(180, 180)
	stars.Size = NumberSequence.new(1.6, 0)
	stars.Parent = anchor
	anchor.Parent = folder
	stars:Emit(18)
	Debris:AddItem(anchor, 1.5)
end

-- Turn a person into a floppy ragdoll and launch them
function PedRenderer.launch(id: number, velocity: Vector3)
	local ped = peds[id]
	if not ped then
		return
	end
	peds[id] = nil
	if not ped.model.Parent then
		ped.model:Destroy()
		return
	end
	local scale = ped.kind.scale
	local torso = ped.parts[1]
	local push = velocity * 0.9 + Vector3.new(math.random(-12, 12), 35 + velocity.Magnitude * 0.35, math.random(-12, 12))
	for index, piece in BODY do
		local p = ped.parts[index]
		if index > 1 then
			local a0 = Instance.new("Attachment")
			a0.Position = (piece[3] - BODY[1][3]) * scale
			if index == 2 then
				a0.Position -= Vector3.new(0, 0.65, 0) * scale
			end
			a0.Parent = torso
			local a1 = Instance.new("Attachment")
			a1.Position = if index == 2 then Vector3.new(0, -0.65, 0) * scale else -piece[4] * scale
			a1.Parent = p
			local joint = Instance.new("BallSocketConstraint")
			joint.Attachment0 = a0
			joint.Attachment1 = a1
			joint.Parent = p
		end
		p.CollisionGroup = "Ragdoll"
		p.CanCollide = true
	end
	for _, p in ped.parts do
		p.Anchored = false
	end
	for _, p in ped.parts do
		p.AssemblyLinearVelocity = push
	end
	torso.AssemblyAngularVelocity = Vector3.new(math.random(-15, 15), math.random(-10, 10), math.random(-15, 15))
	poof(torso.Position, torso.Color)
	task.delay(2.5, function()
		if torso.Parent then
			poof(torso.Position, torso.Color)
		end
		ped.model:Destroy()
	end)
end

return PedRenderer
