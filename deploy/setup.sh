#!/bin/bash
set -e

# FidFleet - Ubuntu Installer Script
# This script sets up the entire server environment.
# You do NOT need to understand Docker to use this.

# Colors
GREEN='\033[0;32m'
BLUE='\033[0;34m'
RED='\033[0;31m'
NC='\033[0m'

echo -e "${BLUE}========================================${NC}"
echo -e "${BLUE}   FidFleet / Traccar Server Installer  ${NC}"
echo -e "${BLUE}========================================${NC}"

# Check root
if [ "$EUID" -ne 0 ]; then 
  echo -e "${RED}Error: Please run as root (use sudo).${NC}"
  echo "Usage: sudo ./setup.sh"
  exit 1
fi

# 1. Update System
echo -e "${BLUE}[1/4] Updating Ubuntu System...${NC}"
apt-get update -Y && apt-get upgrade -y
apt-get install -y curl git unzip

# 2. Install Docker Engine (The engine that runs the app)
if ! command -v docker &> /dev/null; then
    echo -e "${BLUE}[2/4] Installing Docker Engine...${NC}"
    curl -fsSL https://get.docker.com -o get-docker.sh
    sh get-docker.sh
    rm get-docker.sh
    echo -e "${GREEN}Docker installed.${NC}"
else
    echo -e "${GREEN}[2/4] Docker is already installed.${NC}"
fi

# 3. Build and Start the App
echo -e "${BLUE}[3/4] Building Application (This takes a few minutes)...${NC}"
# Force a rebuild to ensure latest code
docker compose down || true
docker compose up -d --build

# 4. Verification
echo -e "${BLUE}[4/4] Verifying Deployment...${NC}"
sleep 5
if docker compose ps | grep "Up"; then
    IP=$(hostname -I | cut -d' ' -f1)
    echo -e "${GREEN}=========================================${NC}"
    echo -e "${GREEN}   SUCCESS! Server is up and running.    ${NC}"
    echo -e "${GREEN}=========================================${NC}"
    echo -e "Access your app at: http://$IP:8082"
    echo -e "Configuration is in: $(pwd)/conf/traccar.xml"
    echo ""
    echo -e "To view logs:  docker compose logs -f"
    echo -e "To stop:       docker compose down"
else
    echo -e "${RED}Something went wrong. Check the logs above.${NC}"
fi
