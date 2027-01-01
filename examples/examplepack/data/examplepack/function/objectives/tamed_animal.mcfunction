# Run by the advancement objectives/tamed_animal, as the player who tamed the animal.
# Take the advancement back first, so that it works again the next time.
advancement revoke @s only examplepack:objectives/tamed_animal
# Tell Frontier Quests: every open "trigger" task with this id is done.
fq trigger @s examplepack:tamed_animal
