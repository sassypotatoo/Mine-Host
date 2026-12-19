tellraw @a[scores={minehost_first_join=1}] {"text":"Welcome to MineHost!","color":"gold","bold":true}
tellraw @a[scores={minehost_first_join=1}] {"text":"First startup: the world chunks are loading for the first time. You may experience some lag, which is completely normal. We recommend waiting a few minutes before playing for a smooth experience.","color":"white"}
scoreboard players reset @a minehost_first_join
