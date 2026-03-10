package com.hexgame;

import com.hexgame.logic.HexGame;
import com.hexgame.gui.HexBoardPanel;
import com.hexgame.gui.SidePanel;
import javax.swing.*;
import java.awt.*;

public class MainFrame extends JFrame {
    private final HexGame game;
    private final HexBoardPanel boardPanel;
    private final SidePanel sidePanel;

    public MainFrame() {
        setTitle("Hex Game - 11x11 Diamond Grid");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLayout(new BorderLayout());
        getContentPane().setBackground(Color.decode("#0a0a0a"));

        game = new HexGame(11);

        boardPanel = new HexBoardPanel(game);

        sidePanel = new SidePanel(game, boardPanel, () -> {
            boardPanel.repaint();
        });

        boardPanel.setSidePanel(sidePanel);

        add(boardPanel, BorderLayout.CENTER);
        add(sidePanel, BorderLayout.EAST);

        setSize(1200, 700);
        setLocationRelativeTo(null);
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
            }
            new MainFrame().setVisible(true);
        });
    }
}
