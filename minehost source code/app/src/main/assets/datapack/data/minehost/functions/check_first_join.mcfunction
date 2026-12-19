execute unless score #welcomed minehost_welcome matches 1 run function minehost:show_welcome
scoreboard players set #welcomed minehost_welcome 1
execute if score #tunnel minehost_welcome matches 1 run function minehost:tunnel_activate
