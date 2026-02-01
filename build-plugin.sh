#!/bin/bash
set -e

echo "Installing dependencies..."
npm install

echo "Building plugin..."
npm run build

echo "Build complete!"
ls -la dist/
