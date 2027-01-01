# Run by the advancement objectives/bullseye, each time the player hits the centre of a target.
advancement revoke @s only examplepack:objectives/bullseye
# Count the hit. The quest sets the count to 0 when it is accepted (see on_accept).
scoreboard players add @s examplepack.bullseyes 1
# At the third one, tell Frontier Quests.
execute if score @s examplepack.bullseyes matches 3.. run fq trigger @s examplepack:three_bullseyes
