-- Builds an open-top car. The driver's client does the driving (see client/Driving).
local CarBuilder = {}

local SLIPPERY = PhysicalProperties.new(1, 0, 0, 100, 1)
local DARK = Color3.fromRGB(35, 35, 45)

function CarBuilder.build(spec, position: Vector3)
	local W, L, R = spec.width, spec.length, spec.wheel
	local model = Instance.new("Model")
	model.Name = "Car"

	-- Wheels hang 0.6 below the chassis centre
	local start = CFrame.new(position + Vector3.new(0, R + 0.8, 0))

	local chassis = Instance.new("Part")
	chassis.Name = "Chassis"
	chassis.Size = Vector3.new(W, 1.4, L)
	chassis.Color = spec.color
	chassis.Material = Enum.Material.SmoothPlastic
	chassis.CustomPhysicalProperties = SLIPPERY
	chassis.CollisionGroup = "Car"
	chassis.CanTouch = false
	chassis.CFrame = start
	chassis.RootPriority = 100
	chassis.Parent = model
	model.PrimaryPart = chassis

	local function attach(p, offset: CFrame)
		p.CanTouch = false
		p.CanQuery = false
		p.CFrame = start * offset
		p.TopSurface = Enum.SurfaceType.Smooth
		p.BottomSurface = Enum.SurfaceType.Smooth
		p.Parent = model
		local weld = Instance.new("Weld")
		weld.Name = p.Name
		weld.Part0 = chassis
		weld.Part1 = p
		weld.C0 = offset
		weld.Parent = chassis
		return weld
	end

	local function trim(name, size, offset, color, material)
		local p = Instance.new("Part")
		p.Name = name
		p.Size = size
		p.Color = color
		p.Material = material or Enum.Material.SmoothPlastic
		p.CanCollide = false
		p.Massless = true
		attach(p, offset)
		return p
	end

	for _, corner in { { "FL", -1, -1 }, { "FR", 1, -1 }, { "BL", -1, 1 }, { "BR", 1, 1 } } do
		local x, z = corner[2] * (W / 2 - 0.2), corner[3] * (L / 2 - R - 0.4)
		-- Invisible slippery balls touch the road, so ramps are smooth...
		local ball = Instance.new("Part")
		ball.Name = "Ball" .. corner[1]
		ball.Shape = Enum.PartType.Ball
		ball.Size = Vector3.one * R * 2
		ball.Transparency = 1
		ball.CustomPhysicalProperties = SLIPPERY
		ball.CollisionGroup = "Car"
		attach(ball, CFrame.new(x * 0.9, -0.6, z))
		-- ...and these wheels are just for show
		local wheel = trim("Wheel" .. corner[1], Vector3.new(1.2, R * 2, R * 2), CFrame.new(x, -0.6, z), DARK)
		wheel.Shape = Enum.PartType.Cylinder
		local hub = trim("Hub", Vector3.new(1.3, R, R), CFrame.new(x, -0.6, z), Color3.fromRGB(220, 220, 230))
		hub.Shape = Enum.PartType.Cylinder
	end

	local dark = spec.color:Lerp(Color3.new(0, 0, 0), 0.25)
	trim("Hood", Vector3.new(W - 0.4, 1.3, L * 0.3), CFrame.new(0, 1.3, -L * 0.33), spec.color)
	trim("Trunk", Vector3.new(W - 0.4, 1.3, L * 0.24), CFrame.new(0, 1.3, L * 0.36), spec.color)
	trim("DoorL", Vector3.new(0.5, 1.3, L * 0.45), CFrame.new(-W / 2 + 0.45, 1.3, L * 0.03), dark)
	trim("DoorR", Vector3.new(0.5, 1.3, L * 0.45), CFrame.new(W / 2 - 0.45, 1.3, L * 0.03), dark)
	trim("Stripe", Vector3.new(W * 0.25, 0.1, L * 0.3), CFrame.new(0, 2, -L * 0.33), Color3.new(1, 1, 1))
	trim("Bumper", Vector3.new(W + 0.6, 1, 0.8), CFrame.new(0, -0.1, -L / 2 - 0.3), Color3.fromRGB(200, 200, 210), Enum.Material.Metal)
	local glass = trim("Windshield", Vector3.new(W - 0.8, 2.2, 0.2), CFrame.new(0, 2.8, -L * 0.17) * CFrame.Angles(math.rad(-20), 0, 0), Color3.fromRGB(170, 220, 255), Enum.Material.Glass)
	glass.Transparency = 0.6
	for side = -1, 1, 2 do
		trim("Headlight", Vector3.new(1.2, 0.7, 0.2), CFrame.new(side * (W / 2 - 1), 1.3, -L * 0.48 - 0.1), Color3.fromRGB(255, 250, 200), Enum.Material.Neon)
		trim("Taillight", Vector3.new(1.2, 0.5, 0.2), CFrame.new(side * (W / 2 - 1), 1.3, L * 0.48 + 0.1), Color3.fromRGB(255, 50, 50), Enum.Material.Neon)
	end

	local seat = Instance.new("VehicleSeat")
	seat.Name = "Seat"
	seat.Size = Vector3.new(2, 0.6, 2)
	seat.Color = DARK
	seat.HeadsUpDisplay = false
	seat.CanCollide = false
	seat.Massless = true
	attach(seat, CFrame.new(0, 1, L * 0.05))

	model:SetAttribute("Spec", spec.name)
	return model
end

return CarBuilder
