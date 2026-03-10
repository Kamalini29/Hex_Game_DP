package com.hexgame.gui;

import com.hexgame.logic.HexGame;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;

public class SidePanel extends JPanel {
    private final HexGame game;
    private final JLabel turnLabel;
    private final JLabel winnerLabel;
    private final DefaultListModel<String> moveModel;
    private final JTextArea aiExplanation;

    private final Color COLOR_BG = Color.decode("#1a1a1a");
    private final Color COLOR_TEXT = Color.decode("#e0e0e0");
    private final Color COLOR_RED = Color.decode("#ff4757");
    private final Color COLOR_BLUE = Color.decode("#3742fa");

    public SidePanel(HexGame game, HexBoardPanel boardPanel, Runnable onReset) {
        this.game = game;
        setLayout(new BorderLayout());
        setBackground(COLOR_BG);
        setPreferredSize(new Dimension(250, 0));
        setBorder(new EmptyBorder(20, 20, 20, 20));

        // Color Selection
        JPanel colorPanel = new JPanel(new FlowLayout(FlowLayout.LEFT));
        colorPanel.setBackground(COLOR_BG);
        JLabel colorLabel = new JLabel("Play As: ");
        colorLabel.setForeground(COLOR_TEXT);
        JComboBox<String> colorBox = new JComboBox<>(new String[] { "Red", "Blue" });
        colorBox.setSelectedItem("Red");
        colorBox.addActionListener(e -> {
            String selected = (String) colorBox.getSelectedItem();
            HexGame.Player newPlayer = "Red".equals(selected) ? HexGame.Player.RED : HexGame.Player.BLUE;
            if (game.getHumanPlayer() != newPlayer) {
                game.setHumanPlayer(newPlayer);
                game.reset();
                onReset.run();
                updateUIState();
                boardPanel.triggerAI();
            }
        });
        colorPanel.add(colorLabel);
        colorPanel.add(colorBox);

        // Top Panel: Title and Status
        JPanel topPanel = new JPanel();
        topPanel.setLayout(new BoxLayout(topPanel, BoxLayout.Y_AXIS));
        topPanel.setBackground(COLOR_BG);

        JLabel title = new JLabel("HEX GAME");
        title.setFont(new Font("Segoe UI", Font.BOLD, 24));
        title.setForeground(Color.WHITE);
        title.setAlignmentX(Component.CENTER_ALIGNMENT);
        topPanel.add(title);
        topPanel.add(Box.createVerticalStrut(20));

        turnLabel = new JLabel("Red's Turn");
        turnLabel.setFont(new Font("Segoe UI", Font.PLAIN, 18));
        turnLabel.setForeground(COLOR_RED);
        turnLabel.setAlignmentX(Component.CENTER_ALIGNMENT);
        topPanel.add(turnLabel);

        topPanel.add(colorPanel); // Add color selection here

        winnerLabel = new JLabel("");
        winnerLabel.setFont(new Font("Segoe UI", Font.BOLD, 18));
        winnerLabel.setAlignmentX(Component.CENTER_ALIGNMENT);
        topPanel.add(winnerLabel);

        add(topPanel, BorderLayout.NORTH);

        // Center Panel: Move History and AI Explanation
        JPanel centerPanel = new JPanel();
        centerPanel.setLayout(new BoxLayout(centerPanel, BoxLayout.Y_AXIS));
        centerPanel.setBackground(COLOR_BG);

        centerPanel.add(new JLabel("Move History"));
        moveModel = new DefaultListModel<>();
        JList<String> moveList = new JList<>(moveModel);
        moveList.setBackground(Color.decode("#2a2a2a"));
        moveList.setForeground(COLOR_TEXT);
        JScrollPane moveScroll = new JScrollPane(moveList);
        moveScroll.setPreferredSize(new Dimension(200, 150));
        centerPanel.add(moveScroll);

        centerPanel.add(Box.createVerticalStrut(20));
        centerPanel.add(new JLabel("AI Explanation"));
        aiExplanation = new JTextArea();
        aiExplanation.setBackground(Color.decode("#2a2a2a"));
        aiExplanation.setForeground(COLOR_TEXT);
        aiExplanation.setEditable(false);
        aiExplanation.setLineWrap(true);
        aiExplanation.setWrapStyleWord(true);
        JScrollPane aiScroll = new JScrollPane(aiExplanation);
        aiScroll.setPreferredSize(new Dimension(200, 100));
        centerPanel.add(aiScroll);

        add(centerPanel, BorderLayout.CENTER);

        // Bottom Panel: New Game Button
        JPanel bottomPanel = new JPanel();
        bottomPanel.setBackground(COLOR_BG);
        bottomPanel.setBorder(new EmptyBorder(10, 0, 0, 0));

        JButton newGameBtn = new JButton("NEW GAME");
        newGameBtn.setPreferredSize(new Dimension(200, 50));
        newGameBtn.setBackground(new Color(39, 174, 96)); // Darker Emerald Green
        newGameBtn.setForeground(Color.WHITE);
        newGameBtn.setOpaque(true);
        newGameBtn.setBorderPainted(false);
        newGameBtn.setFocusPainted(false);
        newGameBtn.setFont(new Font("Segoe UI", Font.BOLD, 18));
        newGameBtn.setCursor(new Cursor(Cursor.HAND_CURSOR));
        newGameBtn.addActionListener(e -> {
            game.reset();
            onReset.run();
            updateUIState();
            boardPanel.triggerAI();
        });
        bottomPanel.add(newGameBtn);
        add(bottomPanel, BorderLayout.SOUTH);
    }

    public void updateUIState() {
        if (game.getWinner() != HexGame.Player.NONE) {
            String winnerText = game.getWinner() == HexGame.Player.RED ? " RED WINS! " : " BLUE WINS! ";
            winnerLabel.setText(" ★ " + winnerText + " ★ ");
            winnerLabel.setOpaque(true);
            winnerLabel.setBackground(game.getWinner() == HexGame.Player.RED ? COLOR_RED : COLOR_BLUE);
            winnerLabel.setForeground(Color.WHITE);
            winnerLabel.setFont(new Font("Segoe UI", Font.BOLD, 22));
            turnLabel.setText("GAME OVER");
            turnLabel.setForeground(COLOR_TEXT);
        } else {
            winnerLabel.setText("");
            winnerLabel.setOpaque(false);
            turnLabel.setText(game.getCurrentPlayer() == HexGame.Player.RED ? "Red's Turn" : "Blue's Turn");
            turnLabel.setForeground(game.getCurrentPlayer() == HexGame.Player.RED ? COLOR_RED : COLOR_BLUE);

            // Highlight if it's AI's turn
            if (game.getCurrentPlayer() == game.getAIPlayer()) {
                turnLabel.setText(turnLabel.getText() + " (AI)");
            } else {
                turnLabel.setText(turnLabel.getText() + " (You)");
            }
        }
    }

    public void addMove(int r, int c, HexGame.Player player) {
        moveModel.addElement((player == HexGame.Player.RED ? "Red: " : "Blue: ") + "(" + r + ", " + c + ")");
    }

    public void setAIExplanation(String text) {
        aiExplanation.setText(text);
    }
}
