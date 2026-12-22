if not game:IsLoaded() then
	game.Loaded:Wait()
end

local ReplicatedStorage = game:GetService("ReplicatedStorage")
local RunService = game:GetService("RunService")
local SoundService = game:GetService("SoundService")
local UserInputService = game:GetService("UserInputService")

local Config = require(ReplicatedStorage.Shared:WaitForChild("Config"))
local Remotes = ReplicatedStorage:WaitForChild("Remotes")
local PedRenderer = require(script.Parent:WaitForChild("PedRenderer"))
local Driving = require(script.Parent:WaitForChild("Driving"))
local Hud = require(script.Parent:WaitForChild("Hud"))

workspace:WaitForChild("Cars")

local function sound(file: string, volume: number)
	local s = Instance.new("Sound")
	s.SoundId = "rbxasset://sounds/" .. file
	s.Volume = volume
	s.Parent = SoundService
	return s
end
local bonk = sound("hit.wav", 0.7)
local ping = sound("electronicpingshort.wav", 0.5)

-- Did my car just run into anyone?
local function checkHits()
	local model = Driving.car
	if not model then
		return
	end
	local root = model.PrimaryPart
	local velocity = root.AssemblyLinearVelocity
	if velocity.Magnitude < Config.HIT_SPEED then
		return
	end
	local halfWidth, halfLength = root.Size.X / 2, root.Size.Z / 2
	for id, ped in PedRenderer.peds do
		if ped.position then
			local scale = ped.kind.scale
			local spot = root.CFrame:PointToObjectSpace(ped.position + Vector3.new(0, 2.5 * scale, 0))
			if math.abs(spot.X) < halfWidth + scale and math.abs(spot.Z) < halfLength + 0.7 + scale and math.abs(spot.Y) < 4 * scale then
				-- Launch right away so it feels instant; the server checks it and gives the points
				PedRenderer.launch(id, velocity)
				Remotes.PedHit:FireServer(id)
				Driving.boost = math.min(1, Driving.boost + 0.12)
				bonk.PlaybackSpeed = 0.9 + math.random() * 0.3
				bonk:Play()
			end
		end
	end
end

Remotes.PedMove.OnClientEvent:Connect(function(list)
	for _, data in list do
		PedRenderer.move(data)
	end
end)
Remotes.PedHit.OnClientEvent:Connect(PedRenderer.launch)
Remotes.Scored.OnClientEvent:Connect(function(points, multiplier, name, position)
	Hud.scored(points, multiplier, name, position)
	ping.PlaybackSpeed = 0.8 + multiplier * 0.15
	ping:Play()
end)
Remotes.RoundOver.OnClientEvent:Connect(Hud.showResults)

RunService.PreSimulation:Connect(Driving.step)
RunService:BindToRenderStep("BonkCity", Enum.RenderPriority.Camera.Value + 1, function(dt)
	Driving.camera(dt)
	PedRenderer.step(dt, workspace.CurrentCamera.CFrame.Position)
	checkHits()
	Hud.step(Driving)
end)

if UserInputService.TouchEnabled then
	Hud.addBoostButton(Driving.setBoost)
end

Remotes.Ready:FireServer()
Hud.banner("Run people over to score! Hit them fast for combos", 5)
