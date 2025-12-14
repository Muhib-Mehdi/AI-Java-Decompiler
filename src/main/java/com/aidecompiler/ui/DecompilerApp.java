package com.aidecompiler.ui;
import com.aidecompiler.ai.*;
import com.aidecompiler.core.DecompilerPipeline;
import com.aidecompiler.core.ClassParser;
import com.aidecompiler.export.ProjectExporter;
import com.aidecompiler.plugin.PluginManager;
import com.aidecompiler.security.SecretRedactor;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.Dragboard;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.*;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import org.objectweb.asm.tree.ClassNode;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
public class DecompilerApp extends Application {
    private final DecompilerPipeline heuristicPipeline = new DecompilerPipeline(new LocalHeuristicFallback());
    private final DecompilerPipeline geminiPipeline = new DecompilerPipeline(new GeminiModelClient());
    private final DecompilerPipeline groqPipeline = new DecompilerPipeline(new GroqModelClient());
    private final DecompilerPipeline openRouterPipeline = new DecompilerPipeline(new OpenRouterClient());
    private final FeedbackManager feedbackManager = new FeedbackManager();
    private final RefactoringAdvisor refactoringAdvisor = new RefactoringAdvisor();
    private final PluginManager pluginManager = new PluginManager();
    private final SecretRedactor secretRedactor = new SecretRedactor();
    private final ClassParser classParser = new ClassParser();
    private Path currentFile;
    private ClassNode currentClassNode;
    private String currentBytecodeDump;
    private final Map<String, String> batchResults = new LinkedHashMap<>();
    private Path lastBatchFile; // Track last JAR/ZIP/folder for dependency graph
    private TextArea codeArea;
    private TextArea bytecodeArea;
    private ComboBox<String> modeSelector;
    private CheckBox secureModeCB;
    private CheckBox refactorCB;
    private Button feedbackBtn;
    private Button depGraphBtn;
    private Button exportBtn;
    private ProgressBar progressBar;
    private Label statusLabel;
    private StackPane rootLayout;
    private VBox startScreen;
    private BorderPane mainView;
    private SplitPane diffPane;
    private boolean diffViewEnabled = false;
    @Override
    public void start(Stage primaryStage) {
        rootLayout = new StackPane();
        rootLayout.getStyleClass().add("root");
        startScreen = createStartScreen(primaryStage);
        mainView = createMainView(primaryStage);
        mainView.setVisible(false);
        rootLayout.getChildren().addAll(mainView, startScreen);
        setupDragAndDrop(rootLayout, primaryStage);
        Scene scene = new Scene(rootLayout, 1280, 800);
        try {
            scene.getStylesheets().add(getClass().getResource("/styles.css").toExternalForm());
        } catch (Exception e) {
            System.err.println("Could not load styles.css: " + e.getMessage());
        }
        primaryStage.setTitle("AI Code Decompiler");
        primaryStage.setScene(scene);
        primaryStage.show();
    }
    private VBox createStartScreen(Stage stage) {
        VBox screen = new VBox(20);
        screen.setAlignment(Pos.CENTER);
        screen.getStyleClass().add("start-screen");
        Label titleLabel = new Label("AI Code Decompiler");
        titleLabel.getStyleClass().add("title-label");
        Button uploadBtn = new Button("Upload .class / .jar File");
        uploadBtn.setStyle("-fx-font-size: 16px; -fx-padding: 15 30;");
        uploadBtn.setOnAction(e -> loadFile(stage));
        modeSelector = new ComboBox<>();
        modeSelector.getItems().addAll(
            "Auto (Smart)", 
            "Heuristic (Fast)", 
            "Gemini", 
            "Groq", 
            "OpenRouter"
        );
        modeSelector.setValue("Auto (Smart)");
        modeSelector.setPrefWidth(220);
        HBox options = new HBox(15);
        options.setAlignment(Pos.CENTER);
        secureModeCB = new CheckBox("Secure Mode");
        secureModeCB.setStyle("-fx-text-fill: #aaa;");
        secureModeCB.setTooltip(new Tooltip("Redact potential secrets from output"));
        refactorCB = new CheckBox("Show Refactoring Tips");
        refactorCB.setStyle("-fx-text-fill: #aaa;");
        refactorCB.setSelected(true);
        options.getChildren().addAll(secureModeCB, refactorCB);
        Label dragLabel = new Label("Drag & drop .class, .jar, or folder here");
        dragLabel.setStyle("-fx-text-fill: #888; -fx-font-style: italic;");
        progressBar = new ProgressBar(0);
        progressBar.setPrefWidth(300);
        progressBar.setVisible(false);
        statusLabel = new Label("");
        statusLabel.setStyle("-fx-text-fill: #888;");
        screen.getChildren().addAll(titleLabel, uploadBtn, modeSelector, options, dragLabel, progressBar, statusLabel);
        return screen;
    }
    private BorderPane createMainView(Stage stage) {
        BorderPane view = new BorderPane();
        view.setPadding(new Insets(10));
        HBox topBar = new HBox(10);
        topBar.setAlignment(Pos.CENTER_LEFT);
        topBar.setPadding(new Insets(0, 0, 10, 0));
        Button backBtn = new Button("← Back");
        backBtn.setOnAction(e -> showStartScreen());
        ToggleButton diffToggle = new ToggleButton("Diff View");
        diffToggle.setOnAction(e -> toggleDiffView(diffToggle.isSelected()));
        depGraphBtn = new Button("Dependency Graph");
        depGraphBtn.setOnAction(e -> showDependencyGraph(stage));
        exportBtn = new Button("Export Project");
        exportBtn.setOnAction(e -> exportProject(stage));
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        topBar.getChildren().addAll(backBtn, diffToggle, depGraphBtn, spacer, exportBtn);
        view.setTop(topBar);
        codeArea = new TextArea();
        codeArea.setEditable(false);
        codeArea.setWrapText(true);
        bytecodeArea = new TextArea();
        bytecodeArea.setEditable(false);
        bytecodeArea.setWrapText(true);
        bytecodeArea.setStyle("-fx-font-family: 'Consolas';");
        diffPane = new SplitPane(bytecodeArea, codeArea);
        diffPane.setOrientation(Orientation.HORIZONTAL);
        diffPane.setDividerPositions(0.4);
        view.setCenter(codeArea); // Default single view
        HBox bottomBar = new HBox(10);
        bottomBar.setAlignment(Pos.CENTER_RIGHT);
        bottomBar.setPadding(new Insets(10, 0, 0, 0));
        feedbackBtn = new Button("Rate & Correct");
        feedbackBtn.setOnAction(e -> showFeedbackDialog(stage));
        feedbackBtn.setVisible(false);
        bottomBar.getChildren().add(feedbackBtn);
        view.setBottom(bottomBar);
        return view;
    }
    private void toggleDiffView(boolean enabled) {
        diffViewEnabled = enabled;
        if (enabled) {
            mainView.setCenter(diffPane);
        } else {
            mainView.setCenter(codeArea);
        }
    }
    private void setupDragAndDrop(StackPane root, Stage stage) {
        root.setOnDragOver(event -> {
            if (event.getGestureSource() != root && event.getDragboard().hasFiles()) {
                event.acceptTransferModes(TransferMode.COPY);
                if (!root.getStyleClass().contains("drop-zone")) {
                    root.getStyleClass().add("drop-zone");
                }
            }
            event.consume();
        });
        root.setOnDragExited(event -> {
            root.getStyleClass().remove("drop-zone");
            event.consume();
        });
        root.setOnDragDropped(event -> {
            Dragboard db = event.getDragboard();
            boolean success = false;
            if (db.hasFiles()) {
                File file = db.getFiles().get(0);
                handleFile(file);
                success = true;
            }
            event.setDropCompleted(success);
            event.consume();
        });
    }
    private void showStartScreen() {
        startScreen.setVisible(true);
        mainView.setVisible(false);
        codeArea.clear();
        bytecodeArea.clear();
        feedbackBtn.setVisible(false);
        batchResults.clear();
    }
    private void loadFile(Stage stage) {
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle("Open Java Class File, JAR, or ZIP");
        fileChooser.getExtensionFilters().addAll(
            new FileChooser.ExtensionFilter("Java Files", "*.class", "*.jar", "*.zip"),
            new FileChooser.ExtensionFilter("All Files", "*.*")
        );
        File file = fileChooser.showOpenDialog(stage);
        if (file != null) {
            handleFile(file);
        }
    }
    private void loadFolder(Stage stage) {
        DirectoryChooser dirChooser = new DirectoryChooser();
        dirChooser.setTitle("Select Folder with .class Files");
        File folder = dirChooser.showDialog(stage);
        if (folder != null && folder.isDirectory()) {
            processFolder(folder);
        }
    }
    private void handleFile(File file) {
        String name = file.getName().toLowerCase();
        if (file.isDirectory()) {
            processFolder(file);
        } else if (name.endsWith(".jar") || name.endsWith(".zip")) {
            processJar(file);
        } else if (name.endsWith(".class")) {
            processFile(file);
        }
    }
    private void processFolder(File folder) {
        lastBatchFile = folder.toPath();
        statusLabel.setText("Processing folder: " + folder.getName());
        progressBar.setVisible(true);
        progressBar.setProgress(0);
        CompletableFuture.runAsync(() -> {
            try {
                List<Path> classFiles = new ArrayList<>();
                Files.walk(folder.toPath())
                    .filter(p -> p.toString().endsWith(".class"))
                    .forEach(classFiles::add);
                int total = classFiles.size();
                int[] processed = {0};
                for (Path classPath : classFiles) {
                    try {
                        String className = classPath.toString()
                            .replace(folder.toString() + File.separator, "")
                            .replace(".class", "")
                            .replace(File.separator, ".");
                        String result = heuristicPipeline.decompile(classPath);
                        batchResults.put(className, result);
                        processed[0]++;
                        final double progress = (double) processed[0] / total;
                        Platform.runLater(() -> {
                            progressBar.setProgress(progress);
                            statusLabel.setText("Processing: " + processed[0] + "/" + total);
                        });
                    } catch (Exception e) {
                        System.err.println("Failed: " + classPath);
                    }
                }
                Platform.runLater(() -> {
                    progressBar.setVisible(false);
                    startScreen.setVisible(false);
                    mainView.setVisible(true);
                    StringBuilder sb = new StringBuilder();
                    sb.append("// Batch decompilation: ").append(batchResults.size()).append(" classes\n\n");
                    for (Map.Entry<String, String> e : batchResults.entrySet()) {
                        sb.append("// ===== ").append(e.getKey()).append(" =====\n");
                        sb.append(e.getValue()).append("\n\n");
                    }
                    codeArea.setText(sb.toString());
                    statusLabel.setText("Decompiled " + batchResults.size() + " classes from folder");
                });
            } catch (Exception e) {
                Platform.runLater(() -> {
                    progressBar.setVisible(false);
                    statusLabel.setText("Error: " + e.getMessage());
                });
            }
        });
    }
    private void processFile(File file) {
        currentFile = file.toPath();
        String mode = modeSelector.getValue();
        secretRedactor.setEnabled(secureModeCB.isSelected());
        startScreen.setVisible(false);
        mainView.setVisible(true);
        codeArea.setText("// Decompiling " + file.getName() + " using " + mode + "...\n// Please wait...");
        feedbackBtn.setVisible(false);
        CompletableFuture.runAsync(() -> {
            try {
                currentClassNode = classParser.parse(file.toPath());
                currentBytecodeDump = heuristicPipeline.getBytecodeDump(file.toPath());
                Platform.runLater(() -> bytecodeArea.setText(currentBytecodeDump));
                boolean useStreaming = mode.contains("Groq");
                if (useStreaming && currentClassNode != null) {
                    GroqModelClient groqClient = new GroqModelClient();
                    Platform.runLater(() -> {
                        codeArea.clear();
                        codeArea.setText("// Streaming from Groq (Llama 3.3 70B)...\n\n");
                    });
                    StringBuilder fullResult = new StringBuilder();
                    fullResult.append("// Decompiled by Groq (Llama 3.3 70B - Streaming)\n\n");
                    groqClient.decompileStreaming(
                        currentClassNode,
                        chunk -> Platform.runLater(() -> {
                            codeArea.appendText(chunk);
                            fullResult.append(chunk);
                        }),
                        () -> Platform.runLater(() -> {
                            String result = fullResult.toString();
                            result = pluginManager.transform(result);
                            if (refactorCB.isSelected()) {
                                result = refactoringAdvisor.appendSuggestions(result);
                            }
                            codeArea.setText(result);
                            feedbackBtn.setVisible(true);
                        }),
                        error -> Platform.runLater(() -> {
                            codeArea.appendText("\n\n// Error: " + error);
                            feedbackBtn.setVisible(true);
                        })
                    );
                } else {
                    DecompilerPipeline pipeline;
                    if (mode.contains("Auto")) {
                        ModelOrchestrator orchestrator = new ModelOrchestrator();
                        ModelOrchestrator.ModelTier tier = orchestrator.selectModel(currentClassNode);
                        pipeline = tier == ModelOrchestrator.ModelTier.FAST ? heuristicPipeline : groqPipeline;
                    } else if (mode.contains("Gemini")) {
                        pipeline = geminiPipeline;
                    } else if (mode.contains("OpenRouter")) {
                        pipeline = openRouterPipeline;
                    } else {
                        pipeline = heuristicPipeline;
                    }
                    String result = pipeline.decompile(file.toPath());
                    result = pluginManager.transform(result);
                    if (refactorCB.isSelected()) {
                        result = refactoringAdvisor.appendSuggestions(result);
                    }
                    final String finalResult = result;
                    Platform.runLater(() -> {
                        animateTyping(finalResult);
                        feedbackBtn.setVisible(true);
                    });
                }
            } catch (Exception e) {
                Platform.runLater(() -> {
                    codeArea.setText("// Error: " + e.getMessage());
                    feedbackBtn.setVisible(true);
                });
            }
        });
    }
    private void animateTyping(String fullText) {
        codeArea.clear();
        final int[] index = {0};
        final int chunkSize = 50; // Characters per frame
        javafx.animation.Timeline timeline = new javafx.animation.Timeline();
        timeline.setCycleCount(javafx.animation.Animation.INDEFINITE);
        javafx.animation.KeyFrame keyFrame = new javafx.animation.KeyFrame(
            javafx.util.Duration.millis(10), // Speed of typing
            event -> {
                if (index[0] < fullText.length()) {
                    int end = Math.min(index[0] + chunkSize, fullText.length());
                    codeArea.appendText(fullText.substring(index[0], end));
                    index[0] = end;
                } else {
                    timeline.stop();
                }
            }
        );
        timeline.getKeyFrames().add(keyFrame);
        timeline.play();
    }
    private void processJar(File jarFile) {
        lastBatchFile = jarFile.toPath();
        statusLabel.setText("Processing JAR: " + jarFile.getName());
        progressBar.setVisible(true);
        progressBar.setProgress(0);
        CompletableFuture.runAsync(() -> {
            try (ZipInputStream zis = new ZipInputStream(new FileInputStream(jarFile))) {
                List<Path> classFiles = new ArrayList<>();
                Path tempDir = Files.createTempDirectory("decompiler_");
                ZipEntry entry;
                while ((entry = zis.getNextEntry()) != null) {
                    if (entry.getName().endsWith(".class") && !entry.isDirectory()) {
                        Path outPath = tempDir.resolve(entry.getName());
                        Files.createDirectories(outPath.getParent());
                        Files.copy(zis, outPath);
                        classFiles.add(outPath);
                    }
                }
                int total = classFiles.size();
                int processed = 0;
                for (Path classPath : classFiles) {
                    try {
                        String className = classPath.toString()
                            .replace(tempDir.toString() + File.separator, "")
                            .replace(".class", "")
                            .replace(File.separator, ".");
                        DecompilerPipeline batchPipeline = classFiles.size() > 10 ? heuristicPipeline : geminiPipeline;
                        String result = batchPipeline.decompile(classPath);
                        batchResults.put(className, result);
                        processed++;
                        final double progress = (double) processed / total;
                        final int proc = processed;
                        Platform.runLater(() -> {
                            progressBar.setProgress(progress);
                            statusLabel.setText("Processing: " + proc + "/" + total);
                        });
                        if (batchPipeline == geminiPipeline) {
                            Thread.sleep(2000); // 2 second delay between Gemini calls
                        }
                    } catch (Exception e) {
                        System.err.println("Failed to decompile: " + classPath + " - " + e.getMessage());
                        batchResults.put(classPath.getFileName().toString(), "// Error: " + e.getMessage());
                    }
                }
                Platform.runLater(() -> {
                    progressBar.setVisible(false);
                    startScreen.setVisible(false);
                    mainView.setVisible(true);
                    StringBuilder sb = new StringBuilder();
                    sb.append("// Batch decompilation complete: ").append(batchResults.size()).append(" classes\n\n");
                    for (Map.Entry<String, String> e : batchResults.entrySet()) {
                        sb.append("// ===== ").append(e.getKey()).append(" =====\n");
                        sb.append(e.getValue()).append("\n\n");
                    }
                    codeArea.setText(sb.toString());
                });
            } catch (Exception e) {
                Platform.runLater(() -> {
                    statusLabel.setText("Error: " + e.getMessage());
                    progressBar.setVisible(false);
                });
            }
        });
    }
    private void showDependencyGraph(Stage stage) {
        if (currentClassNode == null && batchResults.isEmpty()) {
            Alert alert = new Alert(Alert.AlertType.INFORMATION);
            alert.setTitle("Dependency Graph");
            alert.setHeaderText(null);
            alert.setContentText("Please decompile a class file first to view its dependency graph.");
            alert.showAndWait();
            return;
        }
        Stage graphStage = new Stage();
        DependencyGraphView graphView = new DependencyGraphView();
        if (currentClassNode != null) {
            graphStage.setTitle("Dependency Graph - " + currentClassNode.name);
            graphView.analyze(currentClassNode);
        } else if (lastBatchFile != null) {
            graphStage.setTitle("Dependency Graph - " + lastBatchFile.getFileName());
            try {
                String fileName = lastBatchFile.toString().toLowerCase();
                if (fileName.endsWith(".jar") || fileName.endsWith(".zip")) {
                    graphView.analyzeZip(lastBatchFile);
                } else if (java.nio.file.Files.isDirectory(lastBatchFile)) {
                    graphView.analyzeFolder(lastBatchFile);
                }
            } catch (Exception e) {
                System.err.println("Failed to analyze dependencies: " + e.getMessage());
            }
        } else {
            graphStage.setTitle("Dependency Graph");
        }
        Scene scene = new Scene(graphView, 1000, 700);
        scene.setFill(javafx.scene.paint.Color.web("#1a1a2e"));
        graphStage.setScene(scene);
        graphStage.show();
    }
    private void exportProject(Stage stage) {
        if (batchResults.isEmpty() && codeArea.getText().isEmpty()) {
            return;
        }
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle("Select Export Directory");
        File dir = chooser.showDialog(stage);
        if (dir != null) {
            try {
                ProjectExporter exporter = new ProjectExporter();
                Map<String, String> sources = new LinkedHashMap<>();
                if (!batchResults.isEmpty()) {
                    sources.putAll(batchResults);
                } else if (currentClassNode != null) {
                    String className = currentClassNode.name.replace('/', '.');
                    sources.put(className, codeArea.getText());
                }
                exporter.export(dir.toPath(), sources, ProjectExporter.BuildTool.GRADLE);
                Alert alert = new Alert(Alert.AlertType.INFORMATION);
                alert.setTitle("Export Complete");
                alert.setContentText("Project exported to: " + dir.getAbsolutePath());
                alert.showAndWait();
            } catch (Exception e) {
                Alert alert = new Alert(Alert.AlertType.ERROR);
                alert.setTitle("Export Failed");
                alert.setContentText("Error: " + e.getMessage());
                alert.showAndWait();
            }
        }
    }
    private void showFeedbackDialog(Stage stage) {
        if (codeArea.getText().isEmpty() || currentFile == null || currentBytecodeDump == null) {
            return;
        }
        new FeedbackDialog(feedbackManager, currentBytecodeDump, codeArea.getText()).show(stage);
    }
    public static void main(String[] args) {
        launch(args);
    }
}
