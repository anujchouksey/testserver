    #!/bin/bash
    set -e

    # FidFleet - Remote Deployer
    # Run this script on your LOCAL machine to deploy to your VPS.

    GREEN='\033[0;32m'
    BLUE='\033[0;34m'
    NC='\033[0m'

    echo -e "${BLUE}========================================${NC}"
    echo -e "${BLUE}    FidFleet Remote Deployer            ${NC}"
    echo -e "${BLUE}========================================${NC}"

    # 1. Get Connection Details
    read -p "Enter VPS IP Address: " VP_IP
    read -p "Enter VPS Username (usually root): " VP_USER
    VP_USER=${VP_USER:-root}

    TARGET="fidfleet"

    echo ""
    echo -e "${BLUE}[1/2] Uploading files to $VP_USER@$VP_IP...${NC}"
    echo "      (You may be asked for your VPS password)"

    # Upload using rsync
    # We exclude heavy local folders (node_modules, build artifacts, git)
    rsync -avz --progress \
        --exclude 'node_modules' \
        --exclude 'target' \
        --exclude 'build' \
        --exclude '.git' \
        --exclude '.gradle' \
        --exclude '.idea' \
        ../../traccar/ "$VP_USER@$VP_IP:~/$TARGET/"

    echo -e "${GREEN}Upload complete.${NC}"
    echo ""

    # 2. Execute Setup on Remote
    echo -e "${BLUE}[2/2] Connecting to VPS to start setup...${NC}"
    echo "      (Running: sudo ./setup.sh inside the deploy folder)"

    ssh -t "$VP_USER@$VP_IP" "cd ~/$TARGET/deploy && chmod +x setup.sh && sudo ./setup.sh"

    echo ""
    echo -e "${GREEN}Deployment command sent! check the output above.${NC}"
