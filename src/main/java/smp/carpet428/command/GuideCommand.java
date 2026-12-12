package smp.carpet428.command;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import smp.carpet428.Settings428;import smp.carpet428.network.GuideNetworking;import static net.minecraft.commands.Commands.literal;
public final class GuideCommand {private GuideCommand(){}public static void register(CommandDispatcher<CommandSourceStack>d){d.register(literal("guide").requires(s->Settings428.commandGuide).executes(c->{ServerPlayer p;try{p=c.getSource().getPlayerOrException();}catch(Exception e){c.getSource().sendFailure(Component.literal("Las guías se abren dentro del juego."));return 0;}GuideNetworking.send(p,true);return 1;}));}}
