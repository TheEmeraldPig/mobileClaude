-- Input, car movement and the chase camera for your own car.
local ContextActionService = game:GetService("ContextActionService")
local Players = game:GetService("Players")
local ReplicatedStorage = game:GetService("ReplicatedStorage")
local UserInputService = game:GetService("UserInputService")
local Shared = ReplicatedStorage.Shared
local Config = require(Shared.Config)
local Drive = require(Shared.Drive)

local Driving = { boost = 1, boosting = false, speed = 0, car = nil }

local player = Players.LocalPlayer
local wantBoost = false
local grounded = false
local steerShown, wheelSpin, flippedFor = 0, 0, 0
local heading = Vector3.new(0, 0, -1)
local fov = 70
local controls -- Roblox's own movement controls: keyboard, thumbstick and gamepad

task.spawn(function()
	pcall(function()
		local module = player:WaitForChild("PlayerScripts"):WaitForChild("PlayerModule", 10)
		controls = (require :: any)(module):GetControls()
	end)
end)

ContextActionService:BindActionAtPriority("Boost", function(_, state)
	wantBoost = state == Enum.UserInputState.Begin or state == Enum.UserInputState.Change
	return Enum.ContextActionResult.Sink -- so Space doesn't jump out of the car
end, false, 3000, Enum.KeyCode.Space, Enum.KeyCode.LeftShift, Enum.KeyCode.ButtonA)

-- Used by the on-screen button on phones
function Driving.setBoost(on: boolean)
	wantBoost = on
end

local function readInput(seat): (number, number)
	local throttle, steer = seat.ThrottleFloat, seat.SteerFloat
	if controls then
		local ok, move = pcall(function()
			return controls:GetMoveVector()
		end)
		if ok and typeof(move) == "Vector3" then
			throttle, steer = -move.Z, move.X
		end
	end
	if UserInputService:IsGamepadButtonDown(Enum.UserInputType.Gamepad1, Enum.KeyCode.ButtonR2) then
		throttle = 1
	elseif UserInputService:IsGamepadButtonDown(Enum.UserInputType.Gamepad1, Enum.KeyCode.ButtonL2) then
		throttle = -1
	end
	-- A thumbstick pushed mostly sideways should still drive at full speed
	if UserInputService.TouchEnabled and not UserInputService.KeyboardEnabled then
		local push = math.min(1, math.sqrt(throttle * throttle + steer * steer))
		if throttle > -0.5 and push > 0.2 then
			throttle = push
		end
	end
	return math.clamp(throttle, -1, 1), math.clamp(steer, -1, 1)
end

-- Your car, once you are sitting in it
local function findCar()
	local character = player.Character
	local humanoid = character and character:FindFirstChildOfClass("Humanoid")
	local seat = humanoid and humanoid.SeatPart
	local car = seat and seat.Parent
	if car and car:GetAttribute("Owner") == player.UserId and car.PrimaryPart then
		humanoid:SetStateEnabled(Enum.HumanoidStateType.Jumping, false)
		return car, seat
	end
	return nil
end

local function turnWheels(root, car, steer: number, dt: number)
	wheelSpin -= Driving.speed / car.wheel * dt
	steerShown += (steer - steerShown) * math.min(1, dt * 12)
	for _, corner in { "FL", "FR", "BL", "BR" } do
		local weld = root:FindFirstChild("Wheel" .. corner)
		if weld then
			local turn = if string.sub(corner, 1, 1) == "F" then -steerShown * 0.45 else 0
			weld.C0 = CFrame.new(weld.C0.Position) * CFrame.Angles(0, turn, 0) * CFrame.Angles(wheelSpin % (2 * math.pi), 0, 0)
		end
	end
end

function Driving.step(dt: number)
	local model, seat = findCar()
	if model ~= Driving.car then
		Driving.car = model
		Driving.speed, flippedFor = 0, 0
		if model then
			heading = model.PrimaryPart.CFrame.LookVector
		end
	end
	if not model then
		return
	end
	local root = model.PrimaryPart
	local spec = Config.carByName(model:GetAttribute("Spec"))
	local throttle, steer = readInput(seat)

	Driving.boosting = wantBoost and Driving.boost > 0
	Driving.boost = math.clamp(Driving.boost + (if Driving.boosting then -0.4 else 0.08) * dt, 0, 1)
	if Driving.boost == 0 then
		wantBoost = false -- let go and press again
	end

	local frame = root.CFrame
	local velocity = root.AssemblyLinearVelocity
	local spin = root.AssemblyAngularVelocity
	local up = frame.UpVector

	local params = RaycastParams.new()
	params.FilterDescendantsInstances = { workspace.Cars, player.Character }
	params.FilterType = Enum.RaycastFilterType.Exclude
	local hit = workspace:Raycast(root.Position, -up * (spec.wheel + 0.6 + 1.2), params)
	grounded = hit ~= nil and hit.Normal.Y > 0.5

	if grounded then
		local normal = hit.Normal
		local forward = frame.LookVector - normal * frame.LookVector:Dot(normal)
		forward = if forward.Magnitude > 0.01 then forward.Unit else frame.LookVector
		local right = forward:Cross(normal)
		-- Start from the real speed, so walls and crashes slow you down
		local speed = Drive.speed(velocity:Dot(forward), throttle, Driving.boosting, spec, dt)
		local slide = velocity:Dot(right) * math.exp(-6 * dt)
		root.AssemblyLinearVelocity = forward * speed + right * slide + normal * velocity:Dot(normal)
		local yaw = Drive.yaw(speed, steer, spec)
		local current = spin:Dot(normal)
		root.AssemblyAngularVelocity = spin + normal * ((yaw - current) * (1 - math.exp(-12 * dt)))
		Driving.speed = speed
	else
		-- In the air: level out so you land on your wheels
		local level = up:Cross(Vector3.yAxis)
		root.AssemblyAngularVelocity = spin * math.exp(-2 * dt) + level * 8 * dt
		Driving.speed = velocity:Dot(frame.LookVector)
	end

	-- On its side or roof for a moment: pop back upright
	flippedFor = if up.Y < 0.35 then flippedFor + dt else 0
	if flippedFor > 1.2 then
		flippedFor = 0
		root.CFrame = CFrame.lookAlong(root.Position + Vector3.new(0, 3, 0), heading)
		root.AssemblyLinearVelocity = Vector3.zero
		root.AssemblyAngularVelocity = Vector3.zero
	end

	turnWheels(root, spec, steer, dt)
end

function Driving.camera(dt: number)
	local camera = workspace.CurrentCamera
	local model = Driving.car
	if not (model and model.PrimaryPart) then
		if camera.CameraType == Enum.CameraType.Scriptable then
			camera.CameraType = Enum.CameraType.Custom
		end
		return
	end
	local root = model.PrimaryPart
	local look = root.CFrame.LookVector * Vector3.new(1, 0, 1)
	if look.Magnitude > 0.3 then
		local turned = heading:Lerp(look.Unit, 1 - math.exp(-6 * dt))
		heading = if turned.Magnitude > 0.1 then turned.Unit else look.Unit
	end
	local length = root.Size.Z
	local focus = root.Position + Vector3.new(0, 4, 0)
	local offset = -heading * (length + 13) + Vector3.new(0, 7 + length * 0.25, 0)
	-- Move in when a building is in the way
	local params = RaycastParams.new()
	params.FilterDescendantsInstances = { workspace.Cars, player.Character }
	params.FilterType = Enum.RaycastFilterType.Exclude
	local block = workspace:Raycast(focus, offset, params)
	if block then
		offset = offset.Unit * math.max(4, block.Distance - 1.5)
	end
	fov += ((if Driving.boosting then 88 else 70) - fov) * math.min(1, dt * 6)
	camera.CameraType = Enum.CameraType.Scriptable
	camera.FieldOfView = fov
	camera.CFrame = CFrame.lookAt(focus + offset, focus + heading * 10)
end

return Driving
