# First-run test checklist

This plugin was written without a Paper server to run it on, so test it once before an event.
Use a local Paper 1.21.8 server and two accounts. Run `/redeemed give` for the gem, and
`/redeemed cooldown reset` between tries.

## Starts up
- [ ] The server starts with no errors and the console says RedeemedGem enabled
- [ ] `/redeemed give` gives a gold gem with "(Mythic)" in purple under the name and the tooltip below it
- [ ] The action bar shows the three icons with "Ready!"

## Passives
- [ ] Holding the gem: max health becomes 15 hearts (`/redeemed status`)
- [ ] Hero of the Village shows in the effect list and doesn't run out
- [ ] Falling from a height does no damage
- [ ] Full-charge hits sometimes show crit sparks and do double damage
- [ ] `/redeemed take <you>` puts health back to 10 hearts and removes the effect

## Trust (second player)
- [ ] Player B is hit by every power
- [ ] `/redeemed trust B`: none of the powers affect B
- [ ] `/redeemed untrust B`: B is a target again

## Left: charges and Cleave
- [ ] Hit B once with the gem in your main hand: a slash lands right away, then one every 2 seconds
- [ ] Each slash takes 2 hearts off B no matter what armor B wears, and the bar goes 2/3, 1/3, 0/3
- [ ] After using all 3, wait 10 seconds: the bar shows 1/3, then 2/3, and so on, and the timer counts down
- [ ] Starting Cleave at 2/3 charges gives only 2 slashes
- [ ] A totem of undying doesn't save B from a killing slash, and the kill is credited to you

## Left: Dismantle
- [ ] With fewer than 3 charges, hitting the air does nothing
- [ ] With 3/3, hitting the air sends a slash the way you look and the bar shows 6/6 then counts down
- [ ] B standing in the line takes 0.5 hearts per slash, B behind a wall takes nothing
- [ ] After 6 slashes it ends, and the charges are 0/3 and recharging
- [ ] Waiting 6+ seconds between slashes loses the rest

## Middle: Boogie Woogie
- [ ] Double right click with the gem in the offhand: you and B swap places, with particles and a clap
- [ ] Looking at B swaps with B even if another untrusted player is closer
- [ ] With nobody within 10 blocks: a message, and the cooldown does NOT start
- [ ] Hear the clap with the resource pack on (and a snare without it)

## Right: Ice Formation
- [ ] Right click: ice and snow particles in a 5 block circle
- [ ] B inside can't move for 5 seconds and has frost around the whole screen (with the pack)
- [ ] B can't ender pearl out while frozen, and takes no freeze damage
- [ ] You and trusted players inside are not frozen
- [ ] After 5 seconds B is released and the frost is gone

## Config menu
- [ ] `/redeemed config` opens the menu, every page opens
- [ ] Change the charges to 4 or the recharge time, press Save: the bar uses it right away

## Soulbound
- [ ] The gem can't be dropped, put in a chest, or lost on death (it comes back on respawn)
