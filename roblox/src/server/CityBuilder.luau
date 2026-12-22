-- Builds the city out of plain parts when the server starts.
local ReplicatedStorage = game:GetService("ReplicatedStorage")
local City = require(ReplicatedStorage.Shared.City)

local CityBuilder = {}

local rng = Random.new(7)
local WALLS = {
	Color3.fromRGB(240, 150, 120),
	Color3.fromRGB(250, 205, 120),
	Color3.fromRGB(130, 190, 220),
	Color3.fromRGB(170, 150, 215),
	Color3.fromRGB(150, 205, 160),
	Color3.fromRGB(230, 225, 215),
}

local function part(parent, name, size, position, color, material, solid)
	local p = Instance.new("Part")
	p.Name = name
	p.Anchored = true
	p.CanCollide = solid
	p.CanQuery = solid
	p.CanTouch = false
	p.CastShadow = size.Y > 1
	p.Size = size
	p.Position = position
	p.Color = color
	p.Material = material
	p.TopSurface = Enum.SurfaceType.Smooth
	p.BottomSurface = Enum.SurfaceType.Smooth
	p.Parent = parent
	return p
end

local function building(parent, x, z, width, depth)
	local height = rng:NextInteger(2, 7) * 12
	local color = WALLS[rng:NextInteger(1, #WALLS)]
	part(parent, "Building", Vector3.new(width, height, depth), Vector3.new(x, height / 2, z), color, Enum.Material.SmoothPlastic, true)
	part(parent, "Roof", Vector3.new(width + 1.5, 1.5, depth + 1.5), Vector3.new(x, height + 0.75, z), color:Lerp(Color3.new(0, 0, 0), 0.35), Enum.Material.SmoothPlastic, false)
	-- One dark glass band per floor reads as windows
	for y = 7, height - 4, 12 do
		part(parent, "Windows", Vector3.new(width + 0.3, 5, depth + 0.3), Vector3.new(x, y, z), Color3.fromRGB(50, 75, 100), Enum.Material.Glass, false)
	end
end

local function tree(parent, x, z)
	local h = rng:NextNumber(6, 9)
	part(parent, "Trunk", Vector3.new(1.6, h, 1.6), Vector3.new(x, h / 2, z), Color3.fromRGB(120, 80, 50), Enum.Material.Wood, true)
	local leaves = part(parent, "Leaves", Vector3.new(9, 9, 9), Vector3.new(x, h + 2.5, z), Color3.fromRGB(85, 175, 75), Enum.Material.Grass, false)
	leaves.Shape = Enum.PartType.Ball
end

-- Two wedges back to back with a flat top: drive up one side, fly off the other
local function ramp(parent, x, z)
	local color = Color3.fromRGB(255, 190, 50)
	for side = -1, 1, 2 do
		local wedge = Instance.new("WedgePart")
		wedge.Name = "Ramp"
		wedge.Anchored = true
		wedge.Size = Vector3.new(14, 5, 11)
		-- A wedge is tall at its +Z end; turn that end towards the middle
		wedge.CFrame = CFrame.new(x + side * 6.5, 2.5, z) * CFrame.Angles(0, -side * math.pi / 2, 0)
		wedge.Color = color
		wedge.Material = Enum.Material.SmoothPlastic
		wedge.Parent = parent
	end
	part(parent, "RampTop", Vector3.new(2, 5, 14), Vector3.new(x, 2.5, z), Color3.fromRGB(230, 80, 60), Enum.Material.SmoothPlastic, true)
end

function CityBuilder.build(parent)
	local folder = Instance.new("Folder")
	folder.Name = "City"

	local half = City.HALF
	-- The top of the ground is y = 0. Everything flat on it is decoration only,
	-- so there are no edges for cars to catch on.
	part(folder, "Ground", Vector3.new(half * 2, 10, half * 2), Vector3.new(0, -5, 0), Color3.fromRGB(75, 78, 88), Enum.Material.Asphalt, true)

	for side = -1, 1, 2 do
		local offset = side * (half + 2)
		local stripe = Color3.fromRGB(230, 80, 60)
		part(folder, "Wall", Vector3.new(half * 2 + 8, 14, 4), Vector3.new(0, 7, offset), stripe, Enum.Material.SmoothPlastic, true)
		part(folder, "Wall", Vector3.new(4, 14, half * 2 + 8), Vector3.new(offset, 7, 0), stripe, Enum.Material.SmoothPlastic, true)
		-- Tall invisible walls stop flying cars leaving the map
		part(folder, "Barrier", Vector3.new(half * 2 + 8, 300, 4), Vector3.new(0, 164, offset), stripe, Enum.Material.SmoothPlastic, true).Transparency = 1
		part(folder, "Barrier", Vector3.new(4, 300, half * 2 + 8), Vector3.new(offset, 164, 0), stripe, Enum.Material.SmoothPlastic, true).Transparency = 1
	end

	-- Dashed lines along every road, skipping the crossings
	for k = 0, City.GRID do
		local road = (k - City.GRID / 2) * City.PITCH
		for b = 1, City.GRID do
			local mid = (b - (City.GRID + 1) / 2) * City.PITCH
			for d = -2, 2 do
				local along = mid + d * 16
				part(folder, "Line", Vector3.new(1, 0.1, 7), Vector3.new(road, 0.05, along), Color3.fromRGB(250, 240, 200), Enum.Material.SmoothPlastic, false)
				part(folder, "Line", Vector3.new(7, 0.1, 1), Vector3.new(along, 0.05, road), Color3.fromRGB(250, 240, 200), Enum.Material.SmoothPlastic, false)
			end
		end
	end

	for i = 1, City.GRID do
		for j = 1, City.GRID do
			local c = City.center(i, j)
			local kind = City.kind(i, j)
			part(folder, "Sidewalk", Vector3.new(City.BLOCK, 0.2, City.BLOCK), c + Vector3.new(0, 0.1, 0), Color3.fromRGB(190, 190, 195), Enum.Material.Concrete, false)
			if kind == "B" then
				if rng:NextNumber() < 0.35 then
					building(folder, c.X, c.Z, City.BUILDING, City.BUILDING)
				else
					for sx = -1, 1, 2 do
						for sz = -1, 1, 2 do
							building(folder, c.X + sx * 15.5, c.Z + sz * 15.5, 25, 25)
						end
					end
				end
			elseif kind == "P" then
				part(folder, "Grass", Vector3.new(City.BUILDING, 0.2, City.BUILDING), c + Vector3.new(0, 0.2, 0), Color3.fromRGB(110, 190, 90), Enum.Material.Grass, false)
				-- Trees sit off the diagonals, which are walking paths
				for _, spot in { { 0, 22 }, { 0, -22 }, { 22, 0 }, { -22, 0 } } do
					tree(folder, c.X + spot[1], c.Z + spot[2])
				end
			else
				part(folder, "Plaza", Vector3.new(City.BUILDING, 0.2, City.BUILDING), c + Vector3.new(0, 0.2, 0), Color3.fromRGB(225, 205, 175), Enum.Material.Pavement, false)
				ramp(folder, c.X, c.Z + 23)
				ramp(folder, c.X, c.Z - 23)
			end
		end
	end

	folder.Parent = parent
	return folder
end

-- Loose crates to smash through, put back every round
function CityBuilder.crates(parent)
	local old = parent:FindFirstChild("Crates")
	if old then
		old:Destroy()
	end
	local folder = Instance.new("Folder")
	folder.Name = "Crates"
	for i = 1, City.GRID - 1 do
		for j = 1, City.GRID do
			-- A little pyramid beside the middle of a road
			local base = City.center(i, j) + Vector3.new(City.PITCH / 2 + 11, 0, 0)
			for n, spot in { { -1.6, 1.5 }, { 1.6, 1.5 }, { 0, 4.5 } } do
				local crate = Instance.new("Part")
				crate.Name = "Crate" .. n
				crate.Size = Vector3.new(3, 3, 3)
				crate.Position = base + Vector3.new(0, spot[2], spot[1])
				crate.Color = Color3.fromRGB(200, 145, 85)
				crate.Material = Enum.Material.WoodPlanks
				crate.CustomPhysicalProperties = PhysicalProperties.new(0.05, 0.4, 0.2)
				crate.CanTouch = false
				crate.CanQuery = false
				crate.Parent = folder
			end
		end
	end
	folder.Parent = parent
end

return CityBuilder
