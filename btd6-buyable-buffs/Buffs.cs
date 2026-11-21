using System;
using System.Collections.Generic;
using System.Globalization;
using System.Linq;
using BTD_Mod_Helper.Extensions;
using Il2CppAssets.Scripts.Models;
using Il2CppAssets.Scripts.Unity;
using Il2CppNinjaKiwi.Localization;
using MelonLoader;

namespace BuyableBuffs;

/// <summary>
/// One item in the Buff Merchant's shop: the buff one upgrade (or hero level, or Geraldo item) gives to other
/// towers. Items in the same chain follow an upgrade path (Acidic Mixture Dip, Berserker Brew, Stronger Stimulant,
/// Permanent Brew); a later item replaces the earlier one on a tower and is locked until the earlier one has been
/// bought.
/// </summary>
public sealed class BuffItem
{
    /// <summary>Stable id used in saves: the source tower model's name (or the Geraldo item's).</summary>
    public string Key = "";
    public string Chain = "";
    public string ChainName = "";
    public int Index; // position in its chain, 0 = first
    public BuffItem? Previous;
    public string Name = "";
    public string BuffId = "";
    public string BuffLocs = "";
    public List<Fx> Effects = new();

    /// <summary>For buffs that stack in the game (Shinobi Tactics, Ultraboost): how many times.</summary>
    public int MaxStacks = 1;

    public string EffectText => string.Join(", ", Effects.Select(e => e.Text).Where(t => t != ""));

    public int Price(int stack = 1) => Buffs.PricePerLevel * (Index + stack);
}

/// <summary>One stat change, with the text the description shows for it.</summary>
public sealed class Fx
{
    public string Text = "";
    public Action<Model> Apply = _ => { };
}

public static class Buffs
{
    /// <summary>Every item costs this much per level in its chain: the first $1,000, the second $2,000...</summary>
    public const int PricePerLevel = 1000;

    public static object? GameModel => R.Get(Game.instance, "model");

    private static List<BuffItem>? items;
    private static Dictionary<string, BuffItem>? byKey;

    public static List<BuffItem> Items
    {
        get
        {
            if (items != null || GameModel == null) return items ?? new List<BuffItem>();
            try
            {
                items = Discover();
            }
            catch (Exception e)
            {
                MelonLogger.Warning($"[Buyable Buffs] couldn't read the buffs from the game: {e}");
                items = new List<BuffItem>();
            }
            byKey = items.GroupBy(i => i.Key).ToDictionary(g => g.Key, g => g.First());
            MelonLogger.Msg($"[Buyable Buffs] {items.Count} buffs found:");
            foreach (var item in items)
                MelonLogger.Msg(
                    $"    [{item.ChainName} {item.Index + 1}] {item.Name} (${item.Price():N0}{(item.MaxStacks > 1 ? $", stacks {item.MaxStacks}x" : "")}): {item.EffectText}");
            return items;
        }
    }

    public static BuffItem? Get(string key)
    {
        _ = Items;
        return byKey != null && byKey.TryGetValue(key, out var item) ? item : null;
    }

    // ------------------------------------------------------------------ finding every buff

    private sealed class Source
    {
        public object Model = null!;
        public string BaseId = "";
        public int[] Tiers = Array.Empty<int>();
        public int Tier;
        public bool Hero;
    }

    private static List<BuffItem> Discover()
    {
        var sources = new List<Source>();
        foreach (var tower in R.Items(R.Get(GameModel, "towers")))
        {
            var name = R.Str(tower, "name");
            if (name.StartsWith("BuyableBuffs-") || R.Get(tower, "isSubTower", false) ||
                R.Get(tower, "isParagon", false)) continue;
            sources.Add(new Source
            {
                Model = tower,
                BaseId = R.Str(tower, "baseId"),
                Tiers = R.Items(R.Get(tower, "tiers")).Select(Convert.ToInt32).ToArray(),
                Tier = R.Get(tower, "tier", 0),
                Hero = R.Items(R.Get(tower, "behaviors")).Any(b => R.TypeName(b) == "HeroModel")
            });
        }

        var result = new List<BuffItem>();
        foreach (var group in sources.GroupBy(s => s.BaseId))
        {
            if (group.Any(s => s.Hero))
            {
                // a hero: one chain over its levels
                var levels = group.Where(s => s.Hero).OrderBy(s => s.Tier).ToList();
                AddChain(result, group.Key + "_Hero", Loc(group.Key, group.Key), levels, new HashSet<string>());
                continue;
            }

            // a tower: its base buff (e.g. Monkey Village's range), then one chain per upgrade path
            var basic = group.FirstOrDefault(s => s.Tiers.Length == 3 && s.Tiers.All(t => t == 0));
            var baseIcons = new HashSet<string>();
            if (basic != null)
            {
                AddChain(result, group.Key + "_Base", Loc(group.Key, group.Key), new List<Source> { basic }, baseIcons);
                foreach (var m in BuffModels(basic.Model)) baseIcons.Add(R.Str(m, "buffIconName"));
            }
            for (var path = 0; path < 3; path++)
            {
                var p = path;
                var chain = group
                    .Where(s => s.Tiers.Length == 3 && s.Tiers[p] > 0 && s.Tiers.Where((t, i) => i != p).All(t => t == 0))
                    .OrderBy(s => s.Tiers[p])
                    .ToList();
                AddChain(result, $"{group.Key}_Path{p + 1}", $"{Loc(group.Key, group.Key)} path {p + 1}", chain,
                    baseIcons);
            }
        }

        foreach (var item in R.Items(R.Get(GameModel, "geraldoItemModels")))
        foreach (var bm in R.Items(R.Get(item, "behaviorModels")))
        {
            var buff = new BuffItem
            {
                Key = "Geraldo_" + R.Str(item, "name"),
                Chain = "Geraldo_" + R.Str(item, "name"),
                ChainName = "Geraldo",
                Name = Loc(R.Str(item, "locsId"), R.Str(item, "name")),
            };
            AddEffects(buff, bm);
            if (buff.Effects.Count > 0) result.Add(buff);
        }
        return result;
    }

    /// <summary>
    /// Adds the items of one upgrade path / hero: every step that brings in a buff icon the step before didn't have.
    /// Each item gives everything its step buffs other towers with (minus the tower's base buff, a separate item).
    /// </summary>
    private static void AddChain(List<BuffItem> result, string chainId, string chainName, List<Source> steps,
        HashSet<string> exclude)
    {
        BuffItem? previous = null;
        var seenIcons = new HashSet<string>(exclude);
        var index = 0;
        foreach (var step in steps)
        {
            var models = BuffModels(step.Model).Where(m => !exclude.Contains(R.Str(m, "buffIconName"))).ToList();
            if (models.Count == 0) continue;
            var newBuff = models.FirstOrDefault(m => !seenIcons.Contains(R.Str(m, "buffIconName")));
            foreach (var m in models) seenIcons.Add(R.Str(m, "buffIconName"));

            var item = new BuffItem
            {
                Key = R.Str(step.Model, "name"),
                Chain = chainId,
                ChainName = chainName,
                Index = index,
                Previous = previous,
            };
            // the newest buff's icon and name go first
            if (newBuff != null) AddEffects(item, newBuff);
            foreach (var m in models.Where(m => !ReferenceEquals(m, newBuff))) AddEffects(item, m);

            // a step counts if it adds a buff or makes one stronger
            if (item.Effects.Count == 0 || item.EffectText == previous?.EffectText) continue;
            item.Name = StepName(step, newBuff ?? models[0]);
            result.Add(item);
            previous = item;
            index++;
        }
    }

    private static string StepName(Source step, object? newBuff)
    {
        var buffName = newBuff == null ? "" : Loc(R.Str(newBuff, "buffLocsName"), "");
        object? upgrade = null;
        foreach (var name in R.Items(R.Get(step.Model, "appliedUpgrades")))
        {
            var u = R.Call(GameModel, "GetUpgrade", name.ToString());
            if (u != null && (upgrade == null || R.Get(u, "tier", 0) > R.Get(upgrade, "tier", 0))) upgrade = u;
        }
        if (step.Hero)
        {
            var hero = Loc(step.BaseId, step.BaseId);
            return buffName != "" ? $"{buffName} ({hero} lvl {step.Tier})" : $"{hero} level {step.Tier}";
        }
        if (upgrade != null) return Loc(R.Str(upgrade, "name"), R.Str(upgrade, "name"));
        return buffName != "" ? buffName : Loc(step.BaseId, step.BaseId);
    }

    /// <summary>Every behavior on a tower that buffs other towers.</summary>
    private static IEnumerable<object> BuffModels(object tower)
    {
        foreach (var behavior in R.Items(R.Get(tower, "behaviors")))
        {
            var type = R.TypeName(behavior);
            if (IsSupport(behavior)) yield return behavior;
            else if (type == "AbilityModel")
            {
                foreach (var ab in R.Items(R.Get(behavior, "behaviors")))
                    if (R.Str(ab, "buffIconName") != "" || R.TypeName(ab).Contains("CallToArms") ||
                        R.TypeName(ab).Contains("Overclock"))
                        yield return ab;
            }
            else if (type == "AttackModel" && behavior is Model attack)
            {
                foreach (var d in attack.GetDescendants<Model>().ToSystemList())
                    if (R.TypeName(d).StartsWith("Add") && R.TypeName(d).EndsWith("ToProjectileModel"))
                        yield return d;
            }
        }
    }

    private static bool IsSupport(object behavior)
    {
        for (var t = R.Typed(behavior).GetType(); t != null; t = t.BaseType)
            if (t.Name == "SupportModel")
                return true;
        return false;
    }

    // ------------------------------------------------------------------ turning game models into stat changes

    private static float F(object m, string field, float fallback = float.NaN) => R.Get(m, field, fallback);

    private static string Pct(float fraction) =>
        (fraction * 100).ToString(Math.Abs(fraction * 100 % 1) < 0.05 ? "0" : "0.#", CultureInfo.InvariantCulture) + "%";

    private static string Num(float v) => v.ToString(Math.Abs(v % 1) < 0.001 ? "0" : "0.##", CultureInfo.InvariantCulture);

    private static void AddEffects(BuffItem level, object buff)
    {
        if (level.BuffId == "" && R.Str(buff, "buffIconName") is { Length: > 0 } icon)
        {
            level.BuffId = icon;
            level.BuffLocs = R.Str(buff, "buffLocsName");
        }

        var fx = level.Effects;
        var type = R.TypeName(buff);
        switch (type)
        {
            case "RateSupportModel":
            case "RateSupportExplosiveModel":
            case "RateSupportBombExpertModel":
                fx.AddRange(RateFactor(F(buff, "multiplier")));
                break;
            case "ActivateRateSupportZoneModel":
            case "OverclockModel":
                fx.AddRange(RateFactor(F(buff, "rateModifier")));
                break;
            case "OverclockPermanentModel":
                level.MaxStacks = Math.Clamp(R.Get(buff, "maxStacks", 1), 1, 10);
                fx.AddRange(RateFactor(F(buff, "rateModifier")));
                break;
            case "CallToArmsModel":
            {
                var m = F(buff, "multiplier");
                if (!float.IsNaN(m) && m > 0)
                {
                    fx.AddRange(RateFactor(1 / m));
                    fx.Add(PierceScale(m));
                }
                break;
            }
            case "SupportShinobiTacticsModel":
            {
                level.MaxStacks = Math.Clamp(R.Get(buff, "maxStacks", 5), 1, 10);
                var m = F(buff, "multiplier");
                if (!float.IsNaN(m))
                {
                    var bonus = m < 1 ? 1 - m : m - 1;
                    fx.AddRange(RateFactor(1 / (1 + bonus)));
                    fx.Add(PierceScale(1 + bonus));
                }
                break;
            }
            case "RangeSupportModel":
            case "ActivateRangeSupportZoneModel":
            case "MakeshiftAreaRangeSupportModel":
                fx.AddRange(Range(F(buff, type == "MakeshiftAreaRangeSupportModel" ? "rangeMultiplier" : "multiplier", 0),
                    F(buff, "additive", 0)));
                break;
            case "PierceSupportModel":
                fx.Add(PierceAdd(F(buff, "pierce")));
                break;
            case "ActivatePierceSupportZoneModel":
                fx.Add(PierceAdd(F(buff, "pierceIncrease")));
                break;
            case "PiercePercentageSupportModel":
            {
                var p = F(buff, "percentIncrease");
                fx.Add(PierceScale(1 + (p > 1 ? p / 100 : p)));
                break;
            }
            case "DamageSupportModel":
                fx.Add(DamageAdd(F(buff, "increase")));
                break;
            case "ActivateTowerDamageSupportZoneModel":
                fx.Add(DamageAdd(F(buff, "damageIncrease")));
                break;
            case "SubCommanderSupportModel":
                fx.Add(DamageAdd(F(buff, "damageIncrease")));
                fx.Add(PierceAdd(F(buff, "pierceIncrease")));
                break;
            case "VisibilitySupportModel":
            case "ActivateVisibilitySupportZoneModel":
                fx.Add(Camo());
                break;
            case "DamageTypeSupportModel":
                fx.Add(PopTypes(R.Get(buff, "immuneBloonProperties", 0)));
                break;
            case "ProjectileSpeedSupportModel":
                fx.Add(Scale("projectile speed", F(buff, "multiplier"), "TravelStraitModel", "Speed"));
                break;
            case "ActivateProjectileSpeedSupportZoneModel":
                fx.Add(Scale("projectile speed", 1 + F(buff, "speedIncrease"), "TravelStraitModel", "Speed"));
                break;
            case "ProjectileRadiusSupportModel":
                fx.Add(Scale("projectile size", F(buff, "multiplier"), "ProjectileModel", "radius"));
                break;
            case "ProjectileLifespanSupportModel":
                fx.Add(Scale("projectile distance", F(buff, "multiplier"), "TravelStraitModel", "Lifespan"));
                break;
            case "AbilityCooldownScaleSupportModel":
            {
                var s = F(buff, "abilityCooldownSpeedScale");
                if (!float.IsNaN(s) && s > 0)
                {
                    var factor = s >= 1 ? 1 / s : s;
                    fx.Add(new Fx
                    {
                        Text = $"abilities recharge {Pct(1 / factor - 1)} faster",
                        Apply = m => Each(m, "AbilityModel", a => MulAny(a, factor, "Cooldown", "cooldown"))
                    });
                }
                break;
            }
            case "BananaCashIncreaseSupportModel":
                fx.Add(Income(F(buff, "multiplier")));
                break;
            case "MonkeyCityIncomeSupportModel":
                fx.Add(Income(F(buff, "incomeModifier")));
                break;
            case "AddBerserkerBrewToProjectileModel":
            {
                var dmg = F(buff, "damageUp", 0);
                var pierce = F(buff, "pierceUp", 0);
                var rate = F(buff, "rateUp", 0);
                var range = F(buff, "rangeUp", 0);
                if (dmg != 0) fx.Add(DamageAdd(dmg));
                if (pierce != 0) fx.Add(PierceAdd(pierce));
                if (rate != 0) fx.AddRange(RateFactor(1 / (1 + rate)));
                if (range != 0) fx.AddRange(Range(range, 0));
                fx.AddRange(AddedBehaviors(buff));
                break;
            }
            case "AddAcidicMixtureToProjectileModel":
                fx.AddRange(AddedBehaviors(buff));
                break;
            case "SharpeningStoneBehaviorModel":
                fx.Add(PierceAdd(F(buff, "pierceIncrease")));
                break;
            case "JarOfPicklesBehaviorModel":
            {
                fx.Add(DamageAdd(F(buff, "damageIncrease")));
                var scale = F(buff, "attackSpeedScale");
                if (!float.IsNaN(scale) && scale > 0 && Math.Abs(scale - 1) > 0.001f) fx.AddRange(RateFactor(scale));
                var fort = F(buff, "bonusFortDamage", 0);
                if (fort > 0) fx.Add(TagDamage("Fortified", "fortified bloons", fort));
                break;
            }
        }
        fx.RemoveAll(f => f.Text == "");
    }

    /// <summary>Weapon/projectile/tower behaviors a brew adds (acid that hurts MOABs and ceramics, lead popping...).</summary>
    private static IEnumerable<Fx> AddedBehaviors(object brew)
    {
        foreach (var (field, target) in new[]
                 {
                     ("projBehaviors", "ProjectileModel"), ("weapBehaviors", "WeaponModel"), ("towerBehaviors", "")
                 })
        {
            foreach (var b in R.Items(R.Get(brew, field)))
            {
                if (b is not Model behavior) continue;
                var text = DescribeAdded(behavior);
                if (target == "ProjectileModel" && R.TypeName(behavior) == "DamageModifierForTagModel")
                {
                    yield return new Fx
                    {
                        Text = text,
                        Apply = m => Each(m, "ProjectileModel", p =>
                        {
                            if (!HasDamage(p)) return;
                            R2.Append(p, "behaviors", behavior.Duplicate());
                            R.Set(p, "hasDamageModifiers", true);
                        })
                    };
                    continue;
                }
                yield return new Fx
                {
                    Text = text,
                    Apply = m =>
                    {
                        if (target == "") R2.Append(m, "behaviors", behavior.Duplicate());
                        else Each(m, target, t => R2.Append(t, "behaviors", behavior.Duplicate()));
                    }
                };
            }
        }
    }

    private static string DescribeAdded(Model behavior)
    {
        var type = R.TypeName(behavior);
        if (type == "DamageModifierForTagModel")
        {
            var tag = R.Str(behavior, "tag");
            var add = F(behavior, "damageAddative", 0);
            var mult = F(behavior, "damageMultiplier", 1);
            var parts = new List<string>();
            if (add != 0) parts.Add($"+{Num(add)} damage to {TagName(tag)}");
            if (Math.Abs(mult - 1) > 0.001f) parts.Add($"{Pct(mult - 1)} more damage to {TagName(tag)}");
            return string.Join(", ", parts);
        }
        if (type.Contains("Acid")) return "acid that eats away at bloons (including lead)";
        return "";
    }

    private static string TagName(string tag) => tag switch
    {
        "Moabs" => "MOAB-class bloons",
        "Ceramic" => "ceramic bloons",
        "Fortified" => "fortified bloons",
        "Lead" => "lead bloons",
        "Boss" => "bosses",
        _ => tag
    };

    // ------------------------------------------------------------------ effects on a tower model

    private static void Each(Model tower, string typeName, Action<Model> action)
    {
        if (typeName == "TowerModel")
        {
            action(tower);
            return;
        }
        foreach (var d in tower.GetDescendants<Model>().ToSystemList())
            if (R.TypeName(d) == typeName)
                action(d);
    }

    private static void MulAny(object o, float factor, params string[] fields)
    {
        foreach (var f in fields)
        {
            var v = R.Get(o, f, float.NaN);
            if (float.IsNaN(v)) continue;
            R.Set(o, f, v * factor);
            return;
        }
    }

    private static bool HasDamage(Model projectile) =>
        R.Items(R.Get(projectile, "behaviors")).Any(b => R.TypeName(b) == "DamageModel");

    /// <summary>rate is time between attacks, so a factor below 1 means faster attacks.</summary>
    private static IEnumerable<Fx> RateFactor(float factor)
    {
        if (float.IsNaN(factor) || factor <= 0 || Math.Abs(factor - 1) < 0.0001f) yield break;
        var speed = 1 / factor - 1;
        yield return new Fx
        {
            Text = speed > 0 ? $"+{Pct(speed)} attack speed" : $"{Pct(speed)} attack speed",
            Apply = m => Each(m, "WeaponModel", w => MulAny(w, factor, "Rate", "rate"))
        };
    }

    private static IEnumerable<Fx> Range(float multiplier, float additive)
    {
        if (float.IsNaN(multiplier)) multiplier = 0;
        if (float.IsNaN(additive)) additive = 0;
        // the game stores +10% as 0.1 (or occasionally 1.1)
        var fraction = multiplier > 1 ? multiplier - 1 : multiplier;
        if (fraction == 0 && additive == 0) yield break;
        var parts = new List<string>();
        if (fraction != 0) parts.Add($"+{Pct(fraction)} range");
        if (additive != 0) parts.Add($"+{Num(additive)} range");
        yield return new Fx
        {
            Text = string.Join(", ", parts),
            Apply = m =>
            {
                R.Set(m, "range", R.Get(m, "range", 0f) * (1 + fraction) + additive);
                Each(m, "AttackModel", a => R.Set(a, "range", R.Get(a, "range", 0f) * (1 + fraction) + additive));
            }
        };
    }

    private static Fx PierceAdd(float add) => float.IsNaN(add) || add == 0
        ? new Fx()
        : new Fx
        {
            Text = $"+{Num(add)} pierce",
            Apply = m => Each(m, "ProjectileModel", p =>
            {
                var pierce = R.Get(p, "pierce", 0f);
                if (pierce > 0) R.Set(p, "pierce", pierce + add);
            })
        };

    private static Fx PierceScale(float factor) => float.IsNaN(factor) || Math.Abs(factor - 1) < 0.0001f
        ? new Fx()
        : new Fx
        {
            Text = $"+{Pct(factor - 1)} pierce",
            Apply = m => Each(m, "ProjectileModel", p =>
            {
                var pierce = R.Get(p, "pierce", 0f);
                if (pierce > 0) R.Set(p, "pierce", MathF.Ceiling(pierce * factor));
            })
        };

    private static Fx DamageAdd(float add) => float.IsNaN(add) || add == 0
        ? new Fx()
        : new Fx
        {
            Text = $"+{Num(add)} damage",
            Apply = m => Each(m, "DamageModel", d =>
            {
                var damage = R.Get(d, "damage", 0f);
                if (damage > 0) R.Set(d, "damage", damage + add);
            })
        };

    private static Fx TagDamage(string tag, string label, float add) => new()
    {
        Text = $"+{Num(add)} damage to {label}",
        Apply = m => Each(m, "ProjectileModel", p =>
        {
            if (!HasDamage(p)) return;
            var modifier = R.New("Assets.Scripts.Models.Towers.Projectiles.Behaviors.DamageModifierForTagModel",
                new Dictionary<string, object?>
                {
                    ["name"] = "BuyableBuffs_" + tag, ["tag"] = tag, ["damageMultiplier"] = 1f,
                    ["damageAddative"] = add
                });
            if (modifier == null) return;
            R2.Append(p, "behaviors", modifier);
            R.Set(p, "hasDamageModifiers", true);
        })
    };

    private static Fx Camo() => new()
    {
        Text = "can see and pop camo bloons",
        Apply = m => Each(m, "FilterInvisibleModel", f => R.Set(f, "isActive", false))
    };

    private static Fx PopTypes(int immune) => new()
    {
        Text = immune == 0 ? "can pop every bloon type" : "can pop more bloon types",
        Apply = m => Each(m, "DamageModel", d =>
        {
            var current = R.Get(d, "immuneBloonProperties", 0);
            R.Set(d, "immuneBloonProperties", current & immune);
        })
    };

    private static Fx Scale(string what, float factor, string typeName, string field) =>
        float.IsNaN(factor) || factor <= 0 || Math.Abs(factor - 1) < 0.0001f
            ? new Fx()
            : new Fx
            {
                Text = $"{(factor > 1 ? "+" : "")}{Pct(factor - 1)} {what}",
                Apply = m => Each(m, typeName, x => MulAny(x, factor, field))
            };

    private static Fx Income(float m)
    {
        if (float.IsNaN(m) || m == 0) return new Fx();
        var factor = m < 1 ? 1 + m : m;
        return new Fx
        {
            Text = $"+{Pct(factor - 1)} income",
            Apply = t => Each(t, "CashModel", c =>
            {
                MulAny(c, factor, "minimum");
                MulAny(c, factor, "maximum");
            })
        };
    }

    // ------------------------------------------------------------------ text

    public static string Loc(string key, string fallback)
    {
        if (string.IsNullOrEmpty(key)) return fallback;
        try
        {
            var lm = LocalizationManager.Instance;
            if (lm == null) return fallback;
            foreach (var tableName in new[] { "textTable", "defaultTable" })
            {
                var table = R.Get(lm, tableName);
                if (table == null) continue;
                if (R.Call(table, "ContainsKey", key) is true &&
                    R.Call(table, "get_Item", key)?.ToString() is { Length: > 0 } text)
                    return text;
            }
        }
        catch
        {
            // fall through
        }
        return fallback;
    }
}
