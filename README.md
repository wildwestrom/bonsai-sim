# Procedural Bonsai Tree Simulator

## Build and Run

These instructions work for Linux. I don't know if the commands are different for Windows or MacOS.

### Compile

```bash
mkdir -p out
javac -d out src/model/*.java src/sim/*.java src/io/*.java src/ui/*.java
```

### Run

```bash
java -cp out ui.BonsaiFrame
```
