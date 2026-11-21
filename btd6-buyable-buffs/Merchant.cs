using System;
using System.Collections.Generic;
using System.Linq;
using System.Reflection;
using BTD_Mod_Helper.Api;
using BTD_Mod_Helper.Api.Components;
using BTD_Mod_Helper.Api.Enums;
using BTD_Mod_Helper.Api.Towers;
using BTD_Mod_Helper.Extensions;
using Il2CppAssets.Scripts.Models;
using Il2CppAssets.Scripts.Models.Towers;
using Il2CppAssets.Scripts.Models.TowerSets;
using Il2CppAssets.Scripts.Simulation.Towers;
using Il2CppAssets.Scripts.Unity;
using Il2CppAssets.Scripts.Unity.Bridge;
using Il2CppAssets.Scripts.Unity.UI_New.InGame;
using Il2CppAssets.Scripts.Unity.UI_New.InGame.TowerSelectionMenu.TowerSelectionMenuThemes;
using Il2CppInterop.Runtime.InteropTypes.Arrays;
using Il2CppNinjaKiwi.Common.ResourceUtils;
using MelonLoader;
using UnityEngine;

namespace BuyableBuffs;

/// <summary>
/// The Buff Merchant: a monkey you place like any tower. Selecting it opens its shop (like Geraldo's). Pick a buff,
/// then tap the tower that should get it.
/// </summary>
public class BuffMerchant : ModTower
{
    public override TowerSet TowerSet => TowerSet.Support;

    public override string BaseTower => "MonkeyVillage-002";

    public override int Cost => 500;

    public override string DisplayName => "Buff Merchant";

    public override string Description => Shop.FullDescription();

    public override SpriteReference IconReference => CreateSpriteReference(VanillaSprites.BuffIconVillagexx2);

    public override SpriteReference PortraitReference => IconReference;

    public override void ModifyBaseTowerModel(TowerModel towerModel)
    {
        // the merchant itself doesn't attack or buff anything: it only sells
        var keep = R.Items(R.Get(towerModel, "behaviors"))
            .Where(b => R.TypeName(b) is "DisplayModel" or "CreateSoundOnTowerPlaceModel" or "CreateEffectOnPlaceModel")
            .Cast<Model>()
            .ToArray();
        R.Set(towerModel, "behaviors", new Il2CppReferenceArray<Model>(keep));
        R.Set(towerModel, "towerSelectionMenuThemeId", GetId<BuffShopTheme>());
    }
}

/// <summary>The shop shown in the Buff Merchant's selection menu.</summary>
public class BuffShopTheme : ModTsmTheme
{
    private ModHelperPanel? shop;
    private List<(BuffItem item, ModHelperText label, ModHelperImage? locked)> entries = new();
    private float nextRefresh;

    public override void SetupTheme(BaseTSMTheme theme)
    {
        // each copy of the theme gets its own list (the theme object is cloned per menu)
        entries = new List<(BuffItem item, ModHelperText label, ModHelperImage? locked)>();

        shop = theme.gameObject.AddModHelperPanel(new Info("BuyableBuffsShop", InfoPreset.FillParent),
            VanillaSprites.MainBGPanelBlue);
        var scroll = shop.AddScrollPanel(new Info("Items", InfoPreset.FillParent), RectTransform.Axis.Vertical, null,
            12, 20);

        var title = ModHelperPanel.Create(new Info("Title", 780, 90));
        title.AddText(new Info("Text", InfoPreset.FillParent), "Buff Merchant", 52);
        scroll.AddScrollContent(title);

        const int perRow = 4;
        foreach (var chain in Buffs.Items.GroupBy(i => i.ChainName))
        {
            var header = ModHelperPanel.Create(new Info("Chain", 780, 56));
            header.AddText(new Info("Text", InfoPreset.FillParent), chain.Key, 36);
            scroll.AddScrollContent(header);
            foreach (var row in chain.Select((item, i) => (item, i)).GroupBy(x => x.i / perRow))
            {
                var rowPanel = ModHelperPanel.Create(new Info("Row", 780, 200), null, RectTransform.Axis.Horizontal,
                    12);
                foreach (var (item, _) in row)
                {
                    var cell = rowPanel.AddPanel(new Info(item.Key, 185, 200));
                    // the game's own tower-selection button: pressing it starts "pick a tower", like Overclock
                    Shop.AddItemButton(cell.gameObject, item);
                    ModHelperImage? locked = item.Previous == null
                        ? null
                        : cell.AddImage(new Info("Lock", 0, 30, 70), VanillaSprites.LockIcon);
                    var label = cell.AddText(new Info("Label", 0, -70, 185, 70), "", 24);
                    entries.Add((item, label, locked));
                }
                scroll.AddScrollContent(rowPanel);
            }
        }
        shop.SetActive(false);

        // added last so it stays on top of the open shop
        var toggle = theme.gameObject.AddModHelperPanel(new Info("BuyableBuffsToggle", RightArrowX, AboveArrowsY,
            DefaultButtonSize));
        toggle.AddButton(new Info("Button", InfoPreset.FillParent), VanillaSprites.GreenBtnSquare,
            new Action(() => shop?.SetActive(!shop.gameObject.activeSelf)));
        toggle.AddText(new Info("Text", InfoPreset.FillParent), "Shop", 42);

        Refresh();
    }

    public override void TowerChanged(BaseTSMTheme theme, TowerToSimulation tower) => Refresh();

    public override void Update(BaseTSMTheme theme)
    {
        if (shop == null || !shop.gameObject.activeSelf || Time.unscaledTime < nextRefresh) return;
        nextRefresh = Time.unscaledTime + 0.5f;
        Refresh();
    }

    private void Refresh()
    {
        Shop.SyncFromTowers();
        foreach (var (item, label, locked) in entries)
        {
            var isLocked = !Shop.Unlocked(item);
            locked?.SetActive(isLocked);
            label.SetText($"{Short(item.Name)}\n${item.Price():N0}");
        }
    }

    private static string Short(string name) => name.Length <= 20 ? name : name[..19] + "…";
}

/// <summary>"Pick a tower" mode after choosing a buff in the shop.</summary>
public class BuffInput : ModCustomInput
{
    private static BuffItem? Item(CustomInput customInput) => Buffs.Get(R.Str(customInput, "buttonId"));

    public override string GetCantActivateMessage(CustomInput customInput)
    {
        var item = Item(customInput);
        if (item == null) return "That buff isn't available.";
        Shop.SyncFromTowers();
        if (!Shop.Unlocked(item)) return $"Buy {item.Previous!.Name} first to unlock {item.Name}.";
        if (InGame.instance.GetCash() < item.Price()) return $"{item.Name} costs ${item.Price():N0}.";
        return "";
    }

    public override string GetHelperMessage(CustomInput customInput)
    {
        var item = Item(customInput);
        return item == null ? "" : $"Pick a tower for {item.Name}: {item.EffectText}";
    }

    public override bool IsPositionValid(CustomInput customInput, Vector2 cursorPosWorld, bool isCursorInWorld)
    {
        var item = Item(customInput);
        return item != null && isCursorInWorld && Shop.TowerAt(cursorPosWorld) is { } t &&
               Shop.WhyNot(t, item, out _) == null;
    }

    public override void OnInvalidPositionCursorUp(CustomInput customInput, Vector2 cursorPosWorld,
        bool isCursorInWorld)
    {
        var item = Item(customInput);
        if (item == null) return;
        var tower = Shop.TowerAt(cursorPosWorld);
        var reason = tower == null ? "Tap one of your towers." : Shop.WhyNot(tower, item, out _);
        if (reason != null) R.Call(R.Get(customInput, "inputManager"), "SetHelperMessage", reason, 3f);
    }

    public override void OnValidPositionCursorUp(CustomInput customInput, Vector2 cursorPosWorld,
        bool isCursorInWorld)
    {
        var item = Item(customInput);
        var tower = Shop.TowerAt(cursorPosWorld);
        if (item != null && tower != null) Shop.Give(tower, item);
        base.OnValidPositionCursorUp(customInput, cursorPosWorld, isCursorInWorld);
    }
}

internal static class Shop
{
    private static readonly HashSet<string> Bought = new();

    public static void Reset() => Bought.Clear();

    /// <summary>The first buff of a chain is always for sale; each next one unlocks once the one before was bought.</summary>
    public static bool Unlocked(BuffItem item) => item.Previous == null || Bought.Contains(item.Previous.Key);

    /// <summary>After loading a save, anything already on a tower (and what came before it) counts as bought.</summary>
    public static void SyncFromTowers()
    {
        if (InGame.instance == null) return;
        foreach (var tower in InGame.instance.GetTowers())
        foreach (var (owned, _) in BuffMutator.On(tower))
            for (var i = owned; i != null; i = i.Previous)
                Bought.Add(i.Key);
    }

    /// <summary>Why this buff can't go on this tower right now, or null if it can.</summary>
    public static string? WhyNot(Tower tower, BuffItem item, out int newStacks)
    {
        newStacks = 1;
        if (tower.towerModel.GetModTower() is BuffMerchant) return "The merchant can't use its own wares.";
        var current = BuffMutator.On(tower).FirstOrDefault(kv => kv.Key.Chain == item.Chain);
        if (current.Key != null)
        {
            if (current.Key.Index > item.Index) return $"That tower already has {current.Key.Name}, which is stronger.";
            if (current.Key == item)
            {
                if (current.Value >= item.MaxStacks)
                    return item.MaxStacks > 1
                        ? $"That tower already has {item.Name} {item.MaxStacks} times, the most it stacks."
                        : $"That tower already has {item.Name}, and it doesn't stack.";
                newStacks = current.Value + 1;
            }
        }
        if (InGame.instance.GetCash() < item.Price(newStacks)) return $"That costs ${item.Price(newStacks):N0}.";
        return null;
    }

    public static void Give(Tower tower, BuffItem item)
    {
        if (WhyNot(tower, item, out var stacks) is { } reason)
        {
            Message(reason);
            return;
        }
        InGame.instance.AddCash(-item.Price(stacks));
        var buffs = BuffMutator.On(tower);
        foreach (var other in buffs.Keys.Where(k => k.Chain == item.Chain).ToList()) buffs.Remove(other);
        buffs[item] = stacks;
        BuffMutator.Set(tower, buffs);
        Bought.Add(item.Key);
    }

    public static Tower? TowerAt(Vector2 world)
    {
        Tower? best = null;
        var bestDistance = float.MaxValue;
        foreach (var tower in InGame.instance.GetTowers())
        {
            if (!TryPos(tower, out var x, out var y)) continue;
            var d = MathF.Sqrt((x - world.x) * (x - world.x) + (y - world.y) * (y - world.y));
            if (d >= bestDistance) continue;
            bestDistance = d;
            best = tower;
        }
        if (best == null) return null;
        var radius = Math.Max(8f, R.Get(best.towerModel, "radius", 6f) + 3f);
        return bestDistance <= radius ? best : null;
    }

    private static bool TryPos(object tower, out float x, out float y)
    {
        var p = R.Get(tower, "Position");
        x = R.Get(p, "X", float.NaN);
        if (float.IsNaN(x)) x = R.Get(p, "x", float.NaN);
        y = R.Get(p, "Y", float.NaN);
        if (float.IsNaN(y)) y = R.Get(p, "y", float.NaN);
        return !float.IsNaN(x) && !float.IsNaN(y);
    }

    /// <summary>Adds the game's own tower-selection button for this item, wired to the "pick a tower" input.</summary>
    public static void AddItemButton(GameObject parent, BuffItem item)
    {
        var info = new Info("Buy", 0, 30, ModBaseTsmTheme.DefaultIconSize);
        var method = typeof(GameObjectExt).GetMethod("AddTSMButton", BindingFlags.Public | BindingFlags.Static);
        try
        {
            method!.Invoke(null, new object?[]
            {
                parent, info, Icons.Guid(item), item.Key, ModContent.GetId<BuffInput>()
            });
        }
        catch (Exception e)
        {
            MelonLogger.Warning($"[Buyable Buffs] couldn't add the shop button for {item.Name}: {e.InnerException?.Message ?? e.Message}");
        }
    }

    public static string FullDescription()
    {
        var items = Buffs.Items;
        if (items.Count == 0) return "Sells buffs that stay on a tower for the rest of the game.";
        var lines = new List<string>
        {
            "Select the merchant and open its shop. Pick a buff, then tap the tower to give it to. " +
            "Buffs last for the rest of the game. A buff that follows another one unlocks once the earlier one " +
            "has been bought, and replaces it on that tower."
        };
        foreach (var chain in items.GroupBy(i => i.ChainName))
        {
            lines.Add("");
            lines.Add(chain.Key + ":");
            foreach (var item in chain)
                lines.Add($"  {item.Name} (${item.Price():N0}{(item.MaxStacks > 1 ? $", stacks up to {item.MaxStacks}x" : "")}): {item.EffectText}");
        }
        return string.Join("\n", lines);
    }

    public static void Message(string text)
    {
        try
        {
            Game.instance.ShowMessage(text, "Buff Merchant");
        }
        catch
        {
            MelonLogger.Msg($"[Buyable Buffs] {text}");
        }
    }
}
