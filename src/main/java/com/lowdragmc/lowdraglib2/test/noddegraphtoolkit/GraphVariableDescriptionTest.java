package com.lowdragmc.lowdraglib2.test.noddegraphtoolkit;

import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.gui.ui.data.Tooltips;
import com.lowdragmc.lowdraglib2.nodegraphtookit.api.variable.VariableKind;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.variable.VariableDeclarationModel;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;

@GameTestHolder(LDLib2.MOD_ID)
public class GraphVariableDescriptionTest {

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void variableDescriptionShowsInTitleTooltips(GameTestHelper helper) {
        var graphModel = new TestGraph().graphModel;
        var variable = (VariableDeclarationModel) graphModel.createVariable("speed", float.class, 1f, VariableKind.LOCAL);
        var node = graphModel.createVariableNode(variable, new Vector2f(), null, null);
        var title = lines(node.getTitleTooltips());

        variable.setDescription("  \n ");
        helper.assertTrue(lines(node.getTitleTooltips()).equals(title), "a blank description added lines");

        variable.setDescription("  line one\nline two\n\n");
        variable.setTooltips(Tooltips.of("from code"));
        var expected = new ArrayList<>(title);
        expected.addAll(List.of("line one", "line two", "from code"));
        helper.assertTrue(lines(node.getTitleTooltips()).equals(expected),
                "expected " + expected + ", got " + lines(node.getTitleTooltips()));
        helper.succeed();
    }

    private static List<String> lines(Tooltips tooltips) {
        return tooltips.asList().stream().map(Component::getString).toList();
    }
}
